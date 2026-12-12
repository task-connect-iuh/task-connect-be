package vn.taskconnect.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.taskconnect.support.PaperDataCsv;

/**
 * Do SO CHIEU THAT cua vector do {@code gemini-embedding-001} tra ve, de bai bao khong phai viet
 * "so chieu mac dinh cua nha cung cap" ma ghi duoc con so cu the (nguoi phan bien vong 2 yeu cau).
 *
 * <p>Tach rieng khoi {@code PriceLooCosineSnapshotTest} vi phep do nay chi ton DUNG MOT luot quota
 * embedding (test kia ton $N = 40$ luot cho ca tap du lieu). Cung co che bat/tat: chi chay khi co
 * bien moi truong {@code GEMINI_API_KEY}, nen build thuong khong goi mang.
 *
 * <pre>
 * GEMINI_API_KEY=... mvn -o -Dtest=GeminiEmbeddingDimensionalityTest -DfailIfNoTests=false test
 * </pre>
 */
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
class GeminiEmbeddingDimensionalityTest {

    private static final String MODEL = "gemini-embedding-001";

    /**
     * Van ban do la mot mo ta su co that trong pham vi 5 nhom dich vu - khong dung chuoi vo nghia,
     * de neu nha cung cap co cat chieu theo noi dung thi phep do van dai dien cho du lieu that.
     */
    private static final String PROBE_TEXT = "Dieu hoa chay nhung khong lanh, co nuoc nho tu dan lanh";

    @Test
    void should_reportEmbeddingDimensionality_when_modelIsReachable() {
        GeminiEmbeddingClient client = new GeminiEmbeddingClient(new AiProperties(
                new AiProperties.EmbeddingConfig("gemini", System.getenv("GEMINI_API_KEY"), MODEL, 1000),
                new AiProperties.LlmConfig("groq", "unused", "unused", 0),
                new AiProperties.VisionConfig("gemini", "unused", "unused", "unused", 0, null)));

        float[] vector = client.embed(PROBE_TEXT);

        assertThat(vector).as("vector tra ve khong duoc rong").isNotEmpty();
        PaperDataCsv.write("embedding-dimensionality.csv", "model,dimensions",
                List.of(MODEL + "," + vector.length));
    }
}
