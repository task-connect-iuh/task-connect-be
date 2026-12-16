package vn.taskconnect.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.taskconnect.support.PriceLooDataset;

/**
 * Goi THAT {@code gemini-embedding-001} mot lan cho toan bo tap du lieu leave-one-out roi ghi ma
 * tran cosine ra {@code src/test/resources/paper/price-loo-cosine.csv}.
 *
 * <p>Day la test sinh snapshot, KHONG chay trong moi lan build: no chi bat khi co bien moi truong
 * {@code GEMINI_API_KEY}. Ly do tach rieng: moi lan chay ton dung $N$ luot quota embedding ($40$
 * voi tap seed hien tai, han muc $1000$/ngay) va can mang, nen phep danh gia o
 * {@code TaskPriceSuggestionLeaveOneOutTest} doc lai snapshot da commit thay vi tu goi mo hinh.
 * Chay lai khi doi tap du lieu hoac doi model:
 *
 * <pre>
 * GEMINI_API_KEY=... mvn -o -Dtest=PriceLooCosineSnapshotTest -DfailIfNoTests=false test
 * </pre>
 *
 * <p>Ma tran duoc ghi day du (ca hai nua va duong cheo) de file doc duoc bang mat; cosine la do
 * doi xung nen nua duoi chi la ban sao.
 */
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
class PriceLooCosineSnapshotTest {

    private static final String MODEL = "gemini-embedding-001";

    @Test
    void should_writeCosineSnapshot_when_embeddingModelIsReachable() {
        PriceLooDataset dataset = PriceLooDataset.load();
        List<PriceLooDataset.Entry> entries = dataset.entries();
        GeminiEmbeddingClient client = new GeminiEmbeddingClient(new AiProperties(
                new AiProperties.EmbeddingConfig("gemini", System.getenv("GEMINI_API_KEY"), MODEL, 1000),
                new AiProperties.LlmConfig("groq", "unused", "unused", 0),
                new AiProperties.VisionConfig("gemini", "unused", "unused", "unused", 0, null)));

        float[][] vectors = new float[entries.size()][];
        for (int i = 0; i < entries.size(); i++) {
            vectors[i] = client.embed(entries.get(i).embeddingText());
            assertThat(vectors[i]).as("vector cua ban ghi %d khong duoc rong", entries.get(i).taskNo())
                    .isNotEmpty();
        }

        double[][] matrix = new double[entries.size()][entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            for (int j = 0; j < entries.size(); j++) {
                matrix[i][j] = cosine(vectors[i], vectors[j]);
            }
        }

        for (int i = 0; i < entries.size(); i++) {
            assertThat(matrix[i][i]).as("cosine cua mot van ban voi chinh no phai bang 1").isCloseTo(1.0,
                    org.assertj.core.data.Offset.offset(1e-4));
        }

        PriceLooDataset.writeCosineSnapshot(PriceLooDataset.cosineSnapshotSourcePath(), entries, matrix);
        System.out.println("[paper-data] da ghi " + PriceLooDataset.cosineSnapshotSourcePath().toAbsolutePath()
                + " (" + entries.size() + " van ban, model " + MODEL + ")");
    }

    /** Cosine similarity - giong het cong thuc trong TaskPriceSuggestionService. */
    private double cosine(float[] a, float[] b) {
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
