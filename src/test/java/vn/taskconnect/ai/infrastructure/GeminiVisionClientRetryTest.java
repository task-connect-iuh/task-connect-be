package vn.taskconnect.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionRequest;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionResult;

/**
 * Kiem tra vong lap thu lai cua GeminiVisionClient: ngoai 5xx, loi parse JSON va dau ra bi cat
 * (finishReason=MAX_TOKENS) cung phai duoc thu lai bang model du phong; loi 4xx thi khong.
 */
class GeminiVisionClientRetryTest {

    private static final String VALID_JSON = "{\\\"title\\\":\\\"May lanh chay nuoc\\\","
            + "\\\"description\\\":\\\"Nuoc nho giot\\\",\\\"category\\\":{\\\"outcome\\\":\\\"CATEGORY\\\","
            + "\\\"candidateId\\\":\\\"c1\\\",\\\"confidence\\\":95},\\\"clarifyingQuestions\\\":[]}";

    private MockRestServiceServer server;
    private GeminiVisionClient client;

    /** Dung client voi RestClient gan MockRestServiceServer, model chinh/du phong co ten rieng. */
    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        AiProperties props = new AiProperties(null, null,
                new AiProperties.VisionConfig("gemini", "k", "primary-model", "fallback-model", 400, 16384));
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        client = new GeminiVisionClient(props, new PromptTemplates(), mapper, builder.build());
    }

    /** Body response Gemini voi text va finishReason cho truoc. */
    private static String response(String text, String finishReason) {
        return "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"" + text + "\"}]},\"finishReason\":\""
                + finishReason + "\"}],\"usageMetadata\":{\"promptTokenCount\":10,\"candidatesTokenCount\":5}}";
    }

    /** Request mau voi mot byte anh. */
    private static ImageTaskSuggestionRequest request() {
        return new ImageTaskSuggestionRequest(new byte[] {1}, "image/jpeg", List.of());
    }

    /** JSON hong o luot dau -> thu lai bang model du phong va thanh cong. */
    @Test
    void retriesOnJsonParseErrorWithFallbackModel() {
        server.expect(requestTo(Matchers.containsString("primary-model")))
                .andExpect(jsonPath("$.generationConfig.maxOutputTokens").value(16384))
                .andRespond(withSuccess(response("{\\\"title\\\":\\\"cut giua", "STOP"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(Matchers.containsString("fallback-model")))
                .andRespond(withSuccess(response(VALID_JSON, "STOP"), MediaType.APPLICATION_JSON));

        ImageTaskSuggestionResult result = client.suggestTaskFromImage(request());

        assertThat(result.title()).isEqualTo("May lanh chay nuoc");
        server.verify();
    }

    /** finishReason=MAX_TOKENS -> coi la loi tam thoi va thu lai, ke ca khi text trong co ve hop le. */
    @Test
    void retriesOnMaxTokens() {
        server.expect(requestTo(Matchers.containsString("primary-model")))
                .andRespond(withSuccess(response(VALID_JSON, "MAX_TOKENS"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(Matchers.containsString("fallback-model")))
                .andRespond(withSuccess(response(VALID_JSON, "STOP"), MediaType.APPLICATION_JSON));

        assertThat(client.suggestTaskFromImage(request()).category().candidateId()).isEqualTo("c1");
        server.verify();
    }

    /** Cau tra loi bi chia thanh nhieu part -> ghep lai truoc khi parse. */
    @Test
    void joinsMultipleTextParts() {
        String split = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"title\\\":\\\"A\\\",\"},"
                + "{\"text\":\"\\\"description\\\":\\\"B\\\",\\\"category\\\":{\\\"outcome\\\":\\\"OTHER\\\","
                + "\\\"candidateId\\\":null,\\\"confidence\\\":10}}\"}]},\"finishReason\":\"STOP\"}]}";
        server.expect(requestTo(Matchers.containsString("primary-model")))
                .andRespond(withSuccess(split, MediaType.APPLICATION_JSON));

        assertThat(client.suggestTaskFromImage(request()).description()).isEqualTo("B");
        server.verify();
    }

    /** Ca ba luot deu JSON hong -> nem loi sau dung 3 lan goi. */
    @Test
    void givesUpAfterThreeAttempts() {
        server.expect(ExpectedCount.times(3), requestTo(Matchers.containsString("model")))
                .andRespond(withSuccess(response("khong phai json", "STOP"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.suggestTaskFromImage(request())).isInstanceOf(IllegalStateException.class);
        server.verify();
    }

    /** 5xx van duoc thu lai nhu truoc. */
    @Test
    void stillRetriesOn5xx() {
        server.expect(requestTo(Matchers.containsString("primary-model"))).andRespond(withServerError());
        server.expect(requestTo(Matchers.containsString("fallback-model")))
                .andRespond(withSuccess(response(VALID_JSON, "STOP"), MediaType.APPLICATION_JSON));

        assertThat(client.suggestTaskFromImage(request()).title()).isEqualTo("May lanh chay nuoc");
        server.verify();
    }

    /** 4xx khong thu lai: chi mot lan goi roi nem loi. */
    @Test
    void doesNotRetryOn4xx() {
        server.expect(ExpectedCount.once(), requestTo(Matchers.containsString("primary-model")))
                .andRespond(withBadRequest());

        assertThatThrownBy(() -> client.suggestTaskFromImage(request())).isInstanceOf(IllegalStateException.class);
        server.verify();
    }
}
