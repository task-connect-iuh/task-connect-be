package vn.taskconnect.ai.infrastructure;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import vn.taskconnect.ai.api.dto.CategoryClassificationResult;
import vn.taskconnect.ai.api.dto.ClarifyingQuestion;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionRequest;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionResult;

/**
 * Goi Google Gemini API endpoint generateContent (KHAC voi embedContent cua
 * GeminiEmbeddingClient) de doc anh + sinh goi y dien form dang viec. Dung {@link RestClient}
 * co san trong spring-web, khong them dependency Maven moi, cung quy uoc voi
 * GeminiEmbeddingClient/GroqChatClient (khong dung SDK, khong pull model ve local).
 *
 * <p>Hinh dang REQUEST (POST .../models/{model}:generateContent?key={apiKey}, body
 * {"contents": [{"parts": [{"text": ...}, {"inline_data": {"mime_type": ..., "data":
 * base64}}]}], "generationConfig": {"maxOutputTokens": N}}).
 *
 * <p>Tu dong thu lai toi da {@link #MAX_ATTEMPTS} lan cho BA nhom loi tam thoi: (1) Gemini tra
 * 5xx (qua tai), (2) dau ra bi cat do cham gioi han token ({@code finishReason = MAX_TOKENS}),
 * (3) noi dung tra ve khong parse duoc thanh JSON dung luoc do. Nhom (2) va (3) duoc them
 * 2026-11-22 sau thuc nghiem 25 anh cua bai bao: 7/25 luot dau that bai vi loi parse JSON, co
 * che cu chi bat 5xx nen khong thu lai. KHONG retry loi 4xx (400/401/404/429...) vi retry khong
 * giai quyet duoc nguyen nhan (request sai, quota het, model sai ten).
 *
 * <p>Moi luot goi ghi mot dong log {@code [vision-call]} (model, thoi gian, finishReason, so
 * token, ket qua) va moi request ghi mot dong {@code [vision-request]} (tong thoi gian, so
 * luot, co dung model du phong khong) - de tinh do tre trung vi/P95 va so lan dung model du
 * phong tu log, khong can do tay.
 */
@Component
public class GeminiVisionClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiVisionClient.class);

    private static final String ENDPOINT_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";

    /** So lan thu toi da (1 lan goc + 2 lan thu lai). */
    private static final int MAX_ATTEMPTS = 3;
    /** Khoang cho giua cac lan thu lai (ms), tang dan - cung tinh than voi FE (RETRY_DELAYS_MS o SuggestedTaskersPanel.tsx). */
    private static final long[] RETRY_DELAYS_MS = {500, 1500};
    /** Gia tri finishReason Gemini tra khi dau ra bi cat vi cham maxOutputTokens. */
    private static final String FINISH_MAX_TOKENS = "MAX_TOKENS";

    private final AiProperties properties;
    private final PromptTemplates promptTemplates;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    /** Constructor cho Spring - tao RestClient mac dinh (@Autowired vi class co hai constructor). */
    @Autowired
    GeminiVisionClient(AiProperties properties, PromptTemplates promptTemplates, ObjectMapper objectMapper) {
        this(properties, promptTemplates, objectMapper, RestClient.create());
    }

    /** Constructor cho test - cho phep truyen RestClient gan MockRestServiceServer. */
    GeminiVisionClient(AiProperties properties, PromptTemplates promptTemplates, ObjectMapper objectMapper,
            RestClient restClient) {
        this.properties = properties;
        this.promptTemplates = promptTemplates;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    /**
     * Goi Gemini Vision voi anh + prompt (dung PromptTemplates), roi parse noi dung JSON model
     * tra ve thanh ImageTaskSuggestionResult. LAN DAU dung {@code vision.model}, cac lan thu lai
     * doi sang {@code vision.fallbackModel} (mot model khac co the roi vao pool ha tang/quota
     * khac cua Gemini). Nem RuntimeException neu het luot thu lai van loi, hoac gap loi khong
     * thu lai duoc - AiFacadeImpl la noi bat va fallback ve rong, client nay khong tu quyet dinh
     * fallback.
     */
    public ImageTaskSuggestionResult suggestTaskFromImage(ImageTaskSuggestionRequest request) {
        String prompt = promptTemplates.buildImageTaskSuggestionPrompt(request.candidates());
        String base64Image = Base64.getEncoder().encodeToString(request.imageBytes());
        GenerateContentRequest body = new GenerateContentRequest(
                List.of(new Content(List.of(
                        new Part(prompt, null, null), new Part(null, new InlineData(request.mimeType(), base64Image), null)))),
                new GenerationConfig(properties.vision().maxOutputTokens()));

        long requestStart = System.nanoTime();
        RuntimeException lastError = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String model = attempt == 0 ? properties.vision().model() : properties.vision().fallbackModel();
            String url = String.format(ENDPOINT_TEMPLATE, model, properties.vision().apiKey());
            long callStart = System.nanoTime();
            String status;
            try {
                CallOutcome outcome = callAndParse(url, body);
                logCall(attempt, model, callStart, "OK", outcome.finishReason(), outcome.usage());
                logRequest(attempt + 1, requestStart, "OK");
                return outcome.result();
            } catch (HttpServerErrorException ex) {
                lastError = ex;
                status = "HTTP_" + ex.getStatusCode().value();
                logCall(attempt, model, callStart, status, null, null);
            } catch (RetryableResponseException ex) {
                lastError = ex;
                status = ex.status;
                logCall(attempt, model, callStart, status, ex.finishReason, ex.usage);
                log.warn("Gemini Vision ({}) {} (lan thu {}/{}): {}", model, status, attempt + 1, MAX_ATTEMPTS, ex.getMessage());
            } catch (RuntimeException ex) {
                logCall(attempt, model, callStart, "ERROR", null, null);
                logRequest(attempt + 1, requestStart, "ERROR");
                throw new IllegalStateException("Goi Gemini Vision API that bai: " + ex.getMessage(), ex);
            }
            if (attempt < RETRY_DELAYS_MS.length) {
                sleep(RETRY_DELAYS_MS[attempt]);
            }
        }
        logRequest(MAX_ATTEMPTS, requestStart, "EXHAUSTED");
        throw new IllegalStateException(
                "Goi Gemini Vision API that bai sau " + MAX_ATTEMPTS + " lan thu: "
                        + (lastError != null ? lastError.getMessage() : "khong ro loi"), lastError);
    }

    /**
     * Mot lan goi HTTP + parse response. Nem {@link RetryableResponseException} khi dau ra bi cat
     * (MAX_TOKENS) hoac JSON khong parse duoc - de vong lap o suggestTaskFromImage() thu lai.
     */
    private CallOutcome callAndParse(String url, GenerateContentRequest body) {
        GenerateContentResponse response = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(GenerateContentResponse.class);
        if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
            throw new IllegalStateException("Gemini generateContent response rong");
        }
        Candidate candidate = response.candidates().get(0);
        String finishReason = candidate.finishReason();
        UsageMetadata usage = response.usageMetadata();
        String text = joinAnswerText(candidate);
        if (FINISH_MAX_TOKENS.equals(finishReason)) {
            throw new RetryableResponseException("MAX_TOKENS", finishReason, usage,
                    "Dau ra bi cat do cham maxOutputTokens=" + properties.vision().maxOutputTokens(), null);
        }
        if (text == null || text.isBlank()) {
            throw new RetryableResponseException("EMPTY_TEXT", finishReason, usage,
                    "Gemini generateContent khong tra ve noi dung text", null);
        }
        SuggestionJson parsed;
        try {
            parsed = objectMapper.readValue(stripMarkdownFence(text), SuggestionJson.class);
        } catch (JsonProcessingException ex) {
            throw new RetryableResponseException("JSON_PARSE", finishReason, usage, ex.getOriginalMessage(), ex);
        }
        if (parsed.category() == null) {
            throw new RetryableResponseException("JSON_PARSE", finishReason, usage, "Thieu truong category", null);
        }
        CategoryClassificationResult category = new CategoryClassificationResult(
                parsed.category().outcome(), parsed.category().candidateId(),
                parsed.category().confidence(), null);
        List<ClarifyingQuestion> clarifyingQuestions = parsed.clarifyingQuestions() == null
                ? Collections.emptyList() : parsed.clarifyingQuestions();
        return new CallOutcome(
                new ImageTaskSuggestionResult(parsed.title(), parsed.description(), category, clarifyingQuestions),
                finishReason, usage);
    }

    /**
     * Ghep text cua MOI part (bo part "thought") - Gemini co the chia cau tra loi thanh nhieu
     * part; chi doc parts[0] nhu ban cu se nhan JSON cut giua chung.
     */
    private String joinAnswerText(Candidate candidate) {
        if (candidate.content() == null || candidate.content().parts() == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Part part : candidate.content().parts()) {
            if (part.text() != null && !Boolean.TRUE.equals(part.thought())) {
                sb.append(part.text());
            }
        }
        return sb.toString();
    }

    /** Ghi mot dong log cho moi luot goi Gemini - dinh dang key=value de tinh do tre tu log. */
    private void logCall(int attempt, String model, long callStartNanos, String status, String finishReason,
            UsageMetadata usage) {
        long latencyMs = (System.nanoTime() - callStartNanos) / 1_000_000;
        log.info("[vision-call] attempt={} model={} fallback={} status={} latencyMs={} finishReason={} "
                        + "promptTokens={} outputTokens={} thoughtsTokens={}",
                attempt + 1, model, attempt > 0, status, latencyMs, finishReason,
                usage == null ? null : usage.promptTokenCount(),
                usage == null ? null : usage.candidatesTokenCount(),
                usage == null ? null : usage.thoughtsTokenCount());
    }

    /** Ghi mot dong log tong ket cho ca request (gom moi lan thu lai). */
    private void logRequest(int attempts, long requestStartNanos, String outcome) {
        long totalMs = (System.nanoTime() - requestStartNanos) / 1_000_000;
        log.info("[vision-request] attempts={} fallbackUsed={} outcome={} totalLatencyMs={}",
                attempts, attempts > 1, outcome, totalMs);
    }

    /** Cho giua cac lan thu lai - nuot InterruptedException va khoi phuc interrupt flag dung chuan. */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /** Gemini doi khi boc JSON trong markdown code fence du prompt da yeu cau khong lam vay - go bo phong. */
    private String stripMarkdownFence(String content) {
        String trimmed = content.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline >= 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            int lastFence = trimmed.lastIndexOf("```");
            if (lastFence >= 0) {
                trimmed = trimmed.substring(0, lastFence);
            }
        }
        return trimmed.trim();
    }

    /** Loi phan hoi tam thoi (MAX_TOKENS, JSON hong, text rong) - vong lap retry bat va thu lai. */
    static final class RetryableResponseException extends RuntimeException {
        private final String status;
        private final String finishReason;
        private final UsageMetadata usage;

        /** Tao loi kem nhan trang thai va metadata de ghi log. */
        RetryableResponseException(String status, String finishReason, UsageMetadata usage, String message,
                Throwable cause) {
            super(message, cause);
            this.status = status;
            this.finishReason = finishReason;
            this.usage = usage;
        }
    }

    /** Ket qua mot luot goi thanh cong kem metadata de ghi log. */
    private record CallOutcome(ImageTaskSuggestionResult result, String finishReason, UsageMetadata usage) {
    }

    /** Body request theo dung dinh dang generateContent cua Gemini - xem Javadoc class. */
    private record GenerateContentRequest(List<Content> contents, GenerationConfig generationConfig) {
    }

    /** Cau hinh sinh - hien chi dat maxOutputTokens (null thi bo qua, Gemini dung mac dinh cua model). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record GenerationConfig(Integer maxOutputTokens) {
    }

    /** Danh sach part cua mot content. */
    private record Content(List<Part> parts) {
    }

    /** Mot phan tu trong "parts" - request chi dung text HOAC inlineData; response co the co co thought. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record Part(String text, @JsonProperty("inline_data") InlineData inlineData, Boolean thought) {
    }

    /** Anh base64 kem mime type. */
    private record InlineData(@JsonProperty("mime_type") String mimeType, String data) {
    }

    /** Response generateContent - chi map cac truong can dung. */
    private record GenerateContentResponse(List<Candidate> candidates, UsageMetadata usageMetadata) {
    }

    /** Mot candidate kem ly do dung sinh (STOP, MAX_TOKENS, SAFETY...). */
    private record Candidate(Content content, String finishReason) {
    }

    /** So token Gemini bao lai - thoughtsTokenCount la token suy nghi, tinh chung vao maxOutputTokens. */
    record UsageMetadata(Integer promptTokenCount, Integer candidatesTokenCount, Integer thoughtsTokenCount,
            Integer totalTokenCount) {
    }

    /** Hinh dang JSON model tra ve trong text - xem prompt buildImageTaskSuggestionPrompt(). */
    private record SuggestionJson(String title, String description, CategoryJson category,
            List<ClarifyingQuestion> clarifyingQuestions) {
    }

    /** Truong category trong JSON model tra ve. */
    private record CategoryJson(CategoryClassificationResult.ClassificationOutcome outcome, String candidateId,
            int confidence) {
    }
}
