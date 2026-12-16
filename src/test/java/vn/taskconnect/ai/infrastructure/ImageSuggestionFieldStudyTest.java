package vn.taskconnect.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import vn.taskconnect.ai.api.dto.CategoryClassificationRequest.CandidateCategory;
import vn.taskconnect.ai.api.dto.ClarifyingQuestion;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionRequest;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionResult;
import vn.taskconnect.support.PaperDataCsv;

/**
 * Chay TOAN BO tap anh danh gia qua dung luong sinh ban nhap tu anh dang chay
 * ({@link GeminiVisionClient#suggestTaskFromImage}) va ghi dau ra ra CSV, de hai nguoi cham
 * doc lap co the cham chat luong ban nhap (nguoi phan bien vong 2 yeu cau mot phep danh gia
 * chat luong cho phan he anh, khong chi do hanh vi cai dat).
 *
 * <p>Test nay KHONG tu cham diem va KHONG assert chat luong dau ra - no chi la buoc "chay
 * pipeline va thu thap dau ra". Diem so den tu nguoi cham, nhap vao phieu cham do chinh test
 * nay sinh ra. Phan assert o day chi kiem nhung dieu khong phu thuoc chat luong model: goi
 * duoc het so anh, danh muc tra ve nam trong vocab da gui, va so cau hoi lam ro khong vuot 3.
 *
 * <p>Chi chay khi co DU hai bien moi truong, nen build thuong khong goi mang:
 *
 * <pre>
 * GEMINI_API_KEY=... IMAGE_STUDY_DIR=../AITest \
 *   mvn -o -Dtest=ImageSuggestionFieldStudyTest -DfailIfNoTests=false test
 * </pre>
 *
 * <p>Chi phi hạn mức: dung 1 luot vision cho moi anh (25 anh = 25/400 luot noi bo mot ngay).
 */
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "IMAGE_STUDY_DIR", matches = ".+")
class ImageSuggestionFieldStudyTest {

    /** Dung dung model mac dinh cua ung dung - xem ai.vision.model trong application.yml. */
    private static final String VISION_MODEL = System.getenv()
            .getOrDefault("GEMINI_VISION_MODEL", "gemini-3.5-flash-lite");
    private static final String VISION_FALLBACK_MODEL = System.getenv()
            .getOrDefault("GEMINI_VISION_FALLBACK_MODEL", "gemini-3.1-flash-lite");

    /** Nhan nhan dat trong CSV khi model khong tra ve danh muc nao (outcome OTHER). */
    private static final String NO_CATEGORY = "OTHER";

    /** So cau hoi lam ro toi da theo hop dong cua ImageTaskSuggestionResult. */
    private static final int MAX_QUESTIONS = 3;

    /** Trang thai mot anh trong CSV dau ra: goi va parse duoc, hoac that bai het so lan thu. */
    private static final String STATUS_OK = "OK";
    private static final String STATUS_FAILED = "FAILED";

    /** So lan thu cho MOI anh - de phan biet loi ngau nhien voi loi tai hien duoc tren cung anh. */
    private static final int ATTEMPTS_PER_IMAGE = 2;

    /**
     * Gian cach giua hai lan goi (ms). Free tier gemini-3.5-flash-lite gioi han 15 request moi
     * phut (xem comment ai.vision trong application.yml), nen phai giãn nhịp nếu không muốn
     * nhận 429 giữa tập ảnh. Day la cho DUY NHAT trong bo kiem thu dung sleep: no khong cho
     * mot dieu kien nghiep vu nao xay ra (viec do dung Clock.fixed), chi ton trong hạn mức goi
     * cua nha cung cap ben ngoai.
     */
    private static final long PACING_MS = 4_500;

    @Test
    void should_collectImageSuggestionOutputs_when_studyImagesAreAvailable() throws Exception {
        List<CandidateCategory> candidates = loadCandidates();
        assertThat(candidates).as("vocab danh muc phai dung 5 nhom nhu V4 migration").hasSize(5);
        List<String> categoryCodes = candidates.stream().map(CandidateCategory::candidateId).toList();

        Path imageDir = Paths.get(System.getenv("IMAGE_STUDY_DIR"));
        List<TruthRow> truth = loadTruth();
        assertThat(truth).as("khong doc duoc dong nao trong image-study-truth.csv").isNotEmpty();

        // Jackson2ObjectMapperBuilder dung dung cau hinh Spring Boot tu dong tao cho bean
        // ObjectMapper that su duoc tiem vao GeminiVisionClient (quan trong nhat: tat
        // FAIL_ON_UNKNOWN_PROPERTIES - prompt yeu cau model tra ve ca truong suspiciousReason ma
        // CategoryJson khong khai bao). Dung "new ObjectMapper()" tran o day se lam phep do that
        // bai vi mot ly do khong ton tai trong ung dung.
        GeminiVisionClient client = new GeminiVisionClient(visionProperties(), new PromptTemplates(),
                Jackson2ObjectMapperBuilder.json().build());

        List<String> outputRows = new ArrayList<>();
        List<String> ratingRows = new ArrayList<>();
        int callIndex = 0;
        int failed = 0;
        for (TruthRow row : truth) {
            Path imagePath = imageDir.resolve(row.fileName());
            assertThat(imagePath).as("thieu file anh %s", row.fileName()).exists();

            // Mot anh goi that bai KHONG duoc lam dung ca tap do: ty le goi duoc chinh la mot ket
            // qua can bao cao (model doi khi tra JSON bi cat giua chuoi, GeminiVisionClient nem
            // IllegalStateException va AiFacadeImpl se fallback ve rong - tuc nguoi dung khong
            // nhan duoc goi y nao). Thu toi da ATTEMPTS_PER_IMAGE lan de phan biet loi ngau nhien
            // voi loi tai hien duoc, roi ghi trang thai ra CSV va di tiep.
            ImageTaskSuggestionResult result = null;
            List<String> attemptFailures = new ArrayList<>();
            int attempts = 0;
            while (attempts < ATTEMPTS_PER_IMAGE && result == null) {
                if (callIndex++ > 0) {
                    Thread.sleep(PACING_MS);
                }
                attempts++;
                try {
                    result = client.suggestTaskFromImage(new ImageTaskSuggestionRequest(
                            Files.readAllBytes(imagePath), mimeTypeOf(row.fileName()), candidates));
                } catch (RuntimeException ex) {
                    // Ghi lai loi cua TUNG lan thu, ke ca khi lan sau thanh cong: ty le that bai
                    // ngay lan goi dau la mot so lieu rieng, khac voi ty le that bai han.
                    String failure = ex.getClass().getSimpleName() + ": " + ex.getMessage();
                    attemptFailures.add("lan " + attempts + " - " + failure);
                    System.out.println("[paper-data] image-study | " + row.imageId() + " that bai lan "
                            + attempts + ": " + failure);
                }
            }
            String failure = String.join(" || ", attemptFailures);

            if (result == null) {
                failed++;
                outputRows.add(String.join(",", csv(row.imageId()), csv(row.fileName()), csv(VISION_MODEL),
                        csv(row.trueCategory()), csv(STATUS_FAILED), "", "0", "", "", "0", "", "", "",
                        String.valueOf(attempts), csv(failure)));
                continue;
            }

            String returnedCategory = result.category() == null || result.category().candidateId() == null
                    ? NO_CATEGORY
                    : result.category().candidateId();
            if (!NO_CATEGORY.equals(returnedCategory)) {
                assertThat(returnedCategory)
                        .as("model tra ve danh muc ngoai vocab da gui cho anh %s", row.imageId())
                        .isIn(categoryCodes);
            }
            List<ClarifyingQuestion> questions = result.clarifyingQuestions() == null
                    ? List.of()
                    : result.clarifyingQuestions();
            assertThat(questions)
                    .as("so cau hoi lam ro cho anh %s vuot hop dong toi da", row.imageId())
                    .hasSizeLessThanOrEqualTo(MAX_QUESTIONS);

            outputRows.add(String.join(",", csv(row.imageId()), csv(row.fileName()), csv(VISION_MODEL),
                    csv(row.trueCategory()), csv(STATUS_OK), csv(returnedCategory),
                    String.valueOf(result.category() == null ? 0 : result.category().confidence()),
                    csv(result.title()), csv(result.description()), String.valueOf(questions.size()),
                    csv(questionText(questions, 0)), csv(questionText(questions, 1)),
                    csv(questionText(questions, 2)), String.valueOf(attempts), csv(failure)));

            // Phieu cham KHONG chua true_category: nguoi cham tu doi chieu anh voi dau ra, de phan
            // cham danh muc khong bi moc neo boi nhan dung in san truoc mat.
            ratingRows.add(String.join(",", csv(row.imageId()), csv(result.title()),
                    csv(result.description()), String.valueOf(questions.size()),
                    "", "", "", "", "", "", ""));
        }

        PaperDataCsv.write("image-study-outputs.csv",
                "image_id,file_name,model,true_category,status,returned_category,confidence,title,description,"
                        + "num_questions,question_1,question_2,question_3,attempts,failure",
                outputRows);
        PaperDataCsv.write("image-study-rating-sheet.csv",
                "image_id,title,description,num_questions,category_correct,description_has_cause_speculation,"
                        + "description_verdict,q1_necessary,q2_necessary,q3_necessary,rater_note",
                ratingRows);

        assertThat(outputRows).as("moi anh trong tap danh gia phai co dung mot dong ket qua")
                .hasSameSizeAs(truth);
        System.out.println("[paper-data] image-study | tong so anh=" + truth.size() + ", goi duoc="
                + ratingRows.size() + ", that bai=" + failed);
    }

    /** Dung AiProperties chi voi phan vision - phep do nay khong goi embedding hay LLM. */
    private static AiProperties visionProperties() {
        return new AiProperties(new AiProperties.EmbeddingConfig("gemini", "unused", "unused", 0),
                new AiProperties.LlmConfig("groq", "unused", "unused", 0),
                new AiProperties.VisionConfig("gemini", System.getenv("GEMINI_API_KEY"), VISION_MODEL,
                        VISION_FALLBACK_MODEL, 0, null));
    }

    /**
     * Dung ung vien danh muc giong het TaskService.toCandidates(): candidateId la code, contextText
     * la description + " " + keywords. Noi dung 5 danh muc copy nguyen van tu
     * V4__seed_user_service_categories.sql sang test resource de phep do khong can database.
     */
    private static List<CandidateCategory> loadCandidates() {
        List<CandidateCategory> candidates = new ArrayList<>();
        for (Map<String, String> row : readCsvResource("paper/image-study-categories.csv")) {
            candidates.add(new CandidateCategory(row.get("code"), row.get("name"),
                    (row.get("description") + " " + row.get("keywords")).trim()));
        }
        return candidates;
    }

    private static List<TruthRow> loadTruth() {
        List<TruthRow> rows = new ArrayList<>();
        for (Map<String, String> row : readCsvResource("paper/image-study-truth.csv")) {
            rows.add(new TruthRow(row.get("image_id"), row.get("file_name"), row.get("true_category")));
        }
        return rows;
    }

    private static String questionText(List<ClarifyingQuestion> questions, int index) {
        return index < questions.size() ? questions.get(index).text() : "";
    }

    private static String mimeTypeOf(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    /** Boc o CSV: luon dat trong ngoac kep va nhan doi ngoac kep ben trong (dau ra co dau phay). */
    private static String csv(String value) {
        String safe = value == null ? "" : value.replace("\r", " ").replace("\n", " ");
        return '"' + safe.replace("\"", "\"\"") + '"';
    }

    /** Doc mot CSV co header trong test resources, ho tro o duoc boc ngoac kep. */
    private static List<Map<String, String>> readCsvResource(String resourceName) {
        List<String> lines = new ArrayList<>();
        try (var stream = ImageSuggestionFieldStudyTest.class.getClassLoader()
                .getResourceAsStream(resourceName)) {
            if (stream == null) {
                throw new IllegalStateException("Khong tim thay test resource " + resourceName);
            }
            lines.addAll(new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        } catch (IOException ex) {
            throw new UncheckedIOException("Khong doc duoc " + resourceName, ex);
        }
        List<String> header = parseCsvLine(lines.get(0));
        List<Map<String, String>> rows = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) {
                continue;
            }
            List<String> cells = parseCsvLine(line);
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < header.size(); i++) {
                row.put(header.get(i), i < cells.size() ? cells.get(i) : "");
            }
            rows.add(row);
        }
        return rows;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    /** Mot dong trong tap nhan dung: id, ten file that va danh muc dung do nhom xac dinh tai hien truong. */
    private record TruthRow(String imageId, String fileName, String trueCategory) {
    }
}
