package vn.taskconnect.ai.infrastructure;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.taskconnect.ai.api.dto.CategoryClassificationRequest;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionRequest;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionResult;
import vn.taskconnect.support.PaperDataCsv;

/**
 * Chay lai thuc nghiem anh su co cua bai bao: goi Gemini Vision THAT (qua dung
 * GeminiVisionClient cua he thong) cho tung anh trong mot thu muc, ghi ket qua tung anh ra
 * target/paper-data/vision-eval-run.csv. Do tre va so lan dung model du phong lay tu cac dong log
 * [vision-call]/[vision-request] cua client.
 *
 * <p>KHONG chay trong bo test thuong: chi bat khi co bien moi truong VISION_EVAL_DIR (thu muc anh),
 * VISION_EVAL_CATEGORIES (file TSV code/name/description/keywords xuat tu user_service_categories)
 * va GEMINI_API_KEY. Ton quota Gemini that.
 */
@EnabledIfEnvironmentVariable(named = "VISION_EVAL_DIR", matches = ".+")
class GeminiVisionLiveEvalTest {

    /** Khoang nghi giua hai anh (ms) de khong cham gioi han 15 request/phut cua free tier, ke ca khi co retry. */
    private static final long GAP_BETWEEN_IMAGES_MS = 10_000;

    /** Goi Gemini cho tung anh, ghi mot dong CSV moi anh - khong assert, day la phep do chu khong phai kiem thu. */
    @Test
    void runImageSet() throws Exception {
        Path dir = Paths.get(System.getenv("VISION_EVAL_DIR"));
        List<CategoryClassificationRequest.CandidateCategory> candidates =
                loadCandidates(Paths.get(System.getenv("VISION_EVAL_CATEGORIES")));
        AiProperties props = new AiProperties(null, null, new AiProperties.VisionConfig("gemini",
                System.getenv("GEMINI_API_KEY"),
                envOr("GEMINI_VISION_MODEL", "gemini-3.5-flash-lite"),
                envOr("GEMINI_VISION_FALLBACK_MODEL", "gemini-3.1-flash-lite"),
                400,
                Integer.valueOf(envOr("GEMINI_VISION_MAX_OUTPUT_TOKENS", "16384"))));
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        GeminiVisionClient client = new GeminiVisionClient(props, new PromptTemplates(), mapper);

        List<Path> images;
        try (Stream<Path> files = Files.list(dir)) {
            images = files.filter(p -> p.toString().toLowerCase(Locale.ROOT).matches(".*\\.(jpe?g|png|webp)$"))
                    .sorted().toList();
        }
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            Path image = images.get(i);
            String file = image.getFileName().toString();
            String trueCode = file.substring(0, file.lastIndexOf('_'));
            System.out.println("[vision-image] start file=" + file);
            long start = System.nanoTime();
            String row;
            try {
                ImageTaskSuggestionResult r = client.suggestTaskFromImage(
                        new ImageTaskSuggestionRequest(Files.readAllBytes(image), mimeOf(file), candidates));
                String predicted = r.category().candidateId();
                boolean correct = predicted != null && predicted.startsWith(trueCode);
                row = String.join(",", file, trueCode, "OK", String.valueOf(predicted),
                        String.valueOf(r.category().outcome()), String.valueOf(r.category().confidence()),
                        String.valueOf(correct), String.valueOf(r.clarifyingQuestions().size()),
                        String.valueOf((System.nanoTime() - start) / 1_000_000));
                System.out.println("[vision-image] draft file=" + file + " title=" + r.title()
                        + " | description=" + r.description() + " | questions=" + r.clarifyingQuestions());
            } catch (RuntimeException ex) {
                row = String.join(",", file, trueCode, "FAILED", "", "", "", "false", "0",
                        String.valueOf((System.nanoTime() - start) / 1_000_000));
                System.out.println("[vision-image] failed file=" + file + " error=" + ex.getMessage());
            }
            rows.add(row);
            if (i < images.size() - 1) {
                Thread.sleep(GAP_BETWEEN_IMAGES_MS);
            }
        }
        PaperDataCsv.write("vision-eval-run.csv",
                "file,true_category,outcome,predicted_category,classification_outcome,confidence,correct,questions,total_ms",
                rows);
    }

    /** Doc file TSV danh muc thanh danh sach ung vien, ghep description + keywords giong TaskService.buildContextText. */
    private static List<CategoryClassificationRequest.CandidateCategory> loadCandidates(Path tsv) throws IOException {
        List<CategoryClassificationRequest.CandidateCategory> list = new ArrayList<>();
        for (String line : Files.readAllLines(tsv, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            String[] c = line.split("\t", -1);
            list.add(new CategoryClassificationRequest.CandidateCategory(c[0], c[1], (c[2] + " " + c[3]).trim()));
        }
        return list;
    }

    /** Mime type theo duoi file - he thong that chi nhan jpeg/png/webp. */
    private static String mimeOf(String file) {
        String f = file.toLowerCase(Locale.ROOT);
        if (f.endsWith(".png")) {
            return "image/png";
        }
        return f.endsWith(".webp") ? "image/webp" : "image/jpeg";
    }

    /** Gia tri bien moi truong, hoac mac dinh neu chua dat. */
    private static String envOr(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }
}
