package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import vn.taskconnect.ai.api.AiFacade;
import vn.taskconnect.support.PaperDataCsv;
import vn.taskconnect.support.PriceLooDataset;
import vn.taskconnect.task.api.ChangeType;
import vn.taskconnect.task.api.SuppliesStatus;
import vn.taskconnect.task.dto.request.SuggestTaskPriceRequest;
import vn.taskconnect.task.dto.response.TaskPriceSuggestionResponse;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.entity.TaskPriceHistory;
import vn.taskconnect.task.infrastructure.TaskPriceSuggestionProperties;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskPriceHistoryRepository;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.LocationType;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;

/**
 * Danh gia leave-one-out cho goi y gia: lan luot coi tung ban ghi gia da chot la "task moi can
 * goi y", an gia that cua no di, cho {@link TaskPriceSuggestionService} THAT goi y tu $n-1$ ban
 * ghi con lai, roi do sai so so voi gia that. So sanh voi ba moc so sanh (baseline) khong dung
 * embedding.
 *
 * <p><b>Ba moc so sanh.</b> (B1) trung vi toan bo gia da chot trong cung category; (B2) trung vi
 * cua $k = 10$ ban ghi MOI NHAT tren toan he thong, bo qua category; (B3) trung vi toan bo gia da
 * chot tren toan he thong. B2 la moc "theo thoi gian" ma phan bien yeu cau; luu y tap seed ghi
 * tat ca ban ghi cung mot moc {@code NOW(3)} nen "moi nhat" o day duoc lay THEO THU TU trong
 * migration (task_no giam dan) - day la mot xap xi, va ket qua cua B2 phu thuoc vao thu tu do.
 *
 * <p><b>Cosine lay tu dau.</b> Khong goi mang trong test nay. Ma tran cosine $40 \times 40$ do
 * duoc tu mot lan goi that {@code gemini-embedding-001} da duoc commit thanh snapshot (xem
 * {@code PriceLooCosineSnapshotTest}). Tu ma tran do, test dung lai $40$ vector $40$ chieu bang
 * phan tich Cholesky sao cho cosine tung doi KHOP voi ma tran da do (sai so duoc kiem tra va ghi
 * ra CSV), roi stub {@link AiFacade#embed(String)} bang cac vector nay. Nho vay duong chay duoc do
 * la duong chay THAT cua service (loc category, nguong $\tau$, $n_{\min}$, cat top-$k$, trung vi),
 * khong phai mot ban cai lai thuat toan trong test.
 *
 * <p><b>Pham vi ket luan.</b> Tap du lieu la du lieu seed do nhom tu viet (tieu de, mo ta va muc
 * gia), KHONG phai gia thi truong that. Vi vay con so MAE/MAPE o day do "thuat toan truy xuat
 * theo embedding co tai tao duoc muc gia cua chinh tap nay tot hon cac moc trung vi don gian hay
 * khong", chu khong phai do do chinh xac so voi gia thi truong.
 */
class TaskPriceSuggestionLeaveOneOutTest {

    private static final double SIMILARITY_THRESHOLD = 0.70;
    private static final int MIN_SAMPLES = 5;
    private static final int TOP_K = 10;
    private static final Instant NOW = Instant.parse("2026-11-20T03:00:00Z");

    private final TaskPriceHistoryRepository priceHistoryRepository = mock(TaskPriceHistoryRepository.class);
    private final TaskApplicationRepository applicationRepository = mock(TaskApplicationRepository.class);
    private final TaskRepository taskRepository = mock(TaskRepository.class);
    private final UserFacade userFacade = mock(UserFacade.class);
    private final AiFacade aiFacade = mock(AiFacade.class);

    @Test
    void should_measureLeaveOneOutErrorAgainstThreeBaselines_when_cosineSnapshotIsAvailable() {
        PriceLooDataset dataset = PriceLooDataset.load();
        List<PriceLooDataset.Entry> entries = dataset.entries();
        double[][] cosine = dataset.loadCosineMatrix().orElse(null);
        Assumptions.assumeTrue(cosine != null, "Chua co snapshot " + PriceLooDataset.cosineSnapshotResourceName()
                + " - sinh bang: GEMINI_API_KEY=... mvn -o -Dtest=PriceLooCosineSnapshotTest"
                + " -DfailIfNoTests=false test");

        float[][] vectors = reconstructVectors(cosine);
        double maxCosineError = maxCosineError(cosine, vectors);
        assertThat(maxCosineError)
                .as("vector dung lai phai tai tao dung ma tran cosine da do, neu khong moi phep do sau deu sai")
                .isLessThan(1e-3);

        List<String> perRecord = new ArrayList<>();
        List<Long> modelErrors = new ArrayList<>();
        List<Double> modelPercentErrors = new ArrayList<>();
        Map<String, List<Long>> baselineErrorsOnCovered = new HashMap<>();
        Map<String, List<Double>> baselinePercentErrorsOnCovered = new HashMap<>();
        Map<String, List<Long>> baselineErrorsOnAll = new HashMap<>();
        Map<String, List<Double>> baselinePercentErrorsOnAll = new HashMap<>();
        for (String baseline : List.of("B1", "B2", "B3")) {
            baselineErrorsOnCovered.put(baseline, new ArrayList<>());
            baselinePercentErrorsOnCovered.put(baseline, new ArrayList<>());
            baselineErrorsOnAll.put(baseline, new ArrayList<>());
            baselinePercentErrorsOnAll.put(baseline, new ArrayList<>());
        }

        for (int heldOut = 0; heldOut < entries.size(); heldOut++) {
            PriceLooDataset.Entry actual = entries.get(heldOut);
            TaskPriceSuggestionResponse response = suggestWithout(entries, vectors, heldOut);
            Map<String, Long> baselines = Map.of(
                    "B1", categoryMedianWithout(entries, heldOut),
                    "B2", recentKMedianWithout(entries, heldOut),
                    "B3", globalMedianWithout(entries, heldOut));

            for (String baseline : List.of("B1", "B2", "B3")) {
                baselineErrorsOnAll.get(baseline).add(Math.abs(baselines.get(baseline) - actual.amount()));
                baselinePercentErrorsOnAll.get(baseline)
                        .add(100.0 * Math.abs(baselines.get(baseline) - actual.amount()) / actual.amount());
            }

            if (response.available()) {
                long predicted = response.suggestedAmount();
                modelErrors.add(Math.abs(predicted - actual.amount()));
                modelPercentErrors.add(100.0 * Math.abs(predicted - actual.amount()) / actual.amount());
                for (String baseline : List.of("B1", "B2", "B3")) {
                    baselineErrorsOnCovered.get(baseline).add(Math.abs(baselines.get(baseline) - actual.amount()));
                    baselinePercentErrorsOnCovered.get(baseline)
                            .add(100.0 * Math.abs(baselines.get(baseline) - actual.amount()) / actual.amount());
                }
            }

            perRecord.add(String.format("%d,%d,%d,%s,%d,%d,%d,%d",
                    actual.taskNo(), actual.categoryNo(), actual.amount(),
                    response.available() ? String.valueOf(response.suggestedAmount()) : "NA",
                    response.sampleSize(), baselines.get("B1"), baselines.get("B2"), baselines.get("B3")));
        }

        int covered = modelErrors.size();
        PaperDataCsv.write("price-loo-per-record.csv",
                "task_no,category_no,actual_amount,model_suggestion,model_sample_size,b1_category_median,"
                        + "b2_recent_k_median,b3_global_median",
                perRecord);

        List<String> summary = new ArrayList<>();
        summary.add(String.format("Embedding + trung vi top-k,%d,%d,%.2f,%.4f",
                covered, mae(modelErrors), mape(modelPercentErrors), covered / (double) entries.size()));
        List<String> baselineLabels = List.of(
                "B1 trung vi cung category", "B2 trung vi k ban ghi moi nhat", "B3 trung vi toan he thong");
        for (int i = 0; i < 3; i++) {
            String key = "B" + (i + 1);
            summary.add(String.format("%s (tren tap co goi y),%d,%d,%.2f,%.4f", baselineLabels.get(i), covered,
                    mae(baselineErrorsOnCovered.get(key)), mape(baselinePercentErrorsOnCovered.get(key)),
                    covered / (double) entries.size()));
        }
        for (int i = 0; i < 3; i++) {
            String key = "B" + (i + 1);
            summary.add(String.format("%s (tren ca %d ban ghi),%d,%d,%.2f,%.4f", baselineLabels.get(i),
                    entries.size(), entries.size(), mae(baselineErrorsOnAll.get(key)),
                    mape(baselinePercentErrorsOnAll.get(key)), 1.0));
        }
        summary.add(String.format("Sai so tai tao cosine (max),%d,%s,%s,%s", entries.size(),
                String.format("%.2e", maxCosineError), "-", "-"));
        PaperDataCsv.write("price-loo-summary.csv", "method,n,mae_vnd,mape_percent,coverage", summary);

        assertThat(perRecord).as("phai co dung mot dong ket qua cho moi ban ghi").hasSize(entries.size());
        assertThat(covered).as("so ban ghi co goi y khong the vuot tong so ban ghi")
                .isBetween(0, entries.size());
        for (int i = 0; i < 3; i++) {
            String key = "B" + (i + 1);
            assertThat(baselineErrorsOnAll.get(key))
                    .as("moc so sanh %s phai tinh duoc cho moi ban ghi", key).hasSize(entries.size());
        }
    }

    /**
     * Goi {@link TaskPriceSuggestionService} THAT voi tap du lieu da bo ban ghi {@code heldOut},
     * voi tieu de/mo ta cua chinh ban ghi do lam ban nhap dang dien tren form.
     */
    private TaskPriceSuggestionResponse suggestWithout(List<PriceLooDataset.Entry> entries, float[][] vectors,
            int heldOut) {
        PriceLooDataset.Entry target = entries.get(heldOut);
        UUID categoryId = categoryId(target.categoryNo());

        List<ServiceCategorySummary> categories = new ArrayList<>();
        for (int categoryNo = 1; categoryNo <= 5; categoryNo++) {
            categories.add(new ServiceCategorySummary(categoryId(categoryNo), "CAT_" + categoryNo,
                    "Category " + categoryNo, "Seed category " + categoryNo, "", 0));
        }

        List<TaskPriceHistory> histories = new ArrayList<>();
        List<TaskApplication> applications = new ArrayList<>();
        List<Task> tasks = new ArrayList<>();
        Map<String, float[]> vectorByText = new HashMap<>();
        vectorByText.put(target.embeddingText(), vectors[heldOut]);

        for (int i = 0; i < entries.size(); i++) {
            if (i == heldOut) {
                continue;
            }
            PriceLooDataset.Entry entry = entries.get(i);
            UUID taskId = taskId(entry.taskNo());
            UUID applicationId = applicationId(entry.taskNo());

            tasks.add(Task.createOpen(taskId, UUID.randomUUID(), categoryId(entry.categoryNo()), entry.title(),
                    entry.description(), "Dia chi seed", new BigDecimal("10.7769"), new BigDecimal("106.7009"),
                    LocationType.NHA_RIENG, null, SuppliesStatus.UNKNOWN, null, entry.amount(), NOW, 1, NOW));
            applications.add(TaskApplication.submit(applicationId, taskId, UUID.randomUUID(), null, null, NOW));

            TaskPriceHistory history = TaskPriceHistory.propose(UUID.randomUUID(), applicationId,
                    ChangeType.INITIAL_AGREEMENT, entry.amount(), null, UUID.randomUUID(), NOW);
            history.accept(UUID.randomUUID(), NOW);
            histories.add(history);

            vectorByText.put(entry.embeddingText(), vectors[i]);
        }

        when(userFacade.listActiveServiceCategories()).thenReturn(categories);
        when(priceHistoryRepository.findByAcceptedAtIsNotNull()).thenReturn(histories);
        when(applicationRepository.findAllById(any())).thenReturn(applications);
        when(taskRepository.findAllById(any())).thenReturn(tasks);
        when(aiFacade.embed(any())).thenAnswer(invocation -> {
            float[] vector = vectorByText.get(invocation.getArgument(0, String.class));
            return vector == null ? Optional.empty() : Optional.of(vector);
        });

        TaskPriceSuggestionService service = new TaskPriceSuggestionService(priceHistoryRepository,
                applicationRepository, taskRepository, userFacade, aiFacade,
                new TaskPriceSuggestionProperties(SIMILARITY_THRESHOLD, MIN_SAMPLES, TOP_K));
        return service.suggestPrice(new SuggestTaskPriceRequest(categoryId, target.title(), target.description()));
    }

    /** B1: trung vi gia da chot trong cung category, bo ban ghi dang duoc giu lai. */
    private long categoryMedianWithout(List<PriceLooDataset.Entry> entries, int heldOut) {
        int categoryNo = entries.get(heldOut).categoryNo();
        List<Long> amounts = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            if (i != heldOut && entries.get(i).categoryNo() == categoryNo) {
                amounts.add(entries.get(i).amount());
            }
        }
        return median(amounts);
    }

    /**
     * B2: trung vi cua $k$ ban ghi moi nhat tren toan he thong. Tap seed khong co moc thoi gian
     * phan biet nen "moi nhat" duoc xap xi bang task_no giam dan - xem Javadoc class.
     */
    private long recentKMedianWithout(List<PriceLooDataset.Entry> entries, int heldOut) {
        List<PriceLooDataset.Entry> others = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            if (i != heldOut) {
                others.add(entries.get(i));
            }
        }
        others.sort(Comparator.comparingInt(PriceLooDataset.Entry::taskNo).reversed());
        List<Long> amounts = new ArrayList<>();
        for (PriceLooDataset.Entry entry : others.subList(0, Math.min(TOP_K, others.size()))) {
            amounts.add(entry.amount());
        }
        return median(amounts);
    }

    /** B3: trung vi toan bo gia da chot, khong phan biet category. */
    private long globalMedianWithout(List<PriceLooDataset.Entry> entries, int heldOut) {
        List<Long> amounts = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            if (i != heldOut) {
                amounts.add(entries.get(i).amount());
            }
        }
        return median(amounts);
    }

    /** Trung vi - giong het cach lam tron trong TaskPriceSuggestionService. */
    private long median(List<Long> amounts) {
        List<Long> sorted = amounts.stream().sorted().toList();
        int size = sorted.size();
        int mid = size / 2;
        if (size % 2 == 1) {
            return sorted.get(mid);
        }
        return Math.round((sorted.get(mid - 1) + sorted.get(mid)) / 2.0);
    }

    private long mae(List<Long> errors) {
        if (errors.isEmpty()) {
            return 0;
        }
        long sum = 0;
        for (long error : errors) {
            sum += error;
        }
        return Math.round(sum / (double) errors.size());
    }

    private double mape(List<Double> percentErrors) {
        if (percentErrors.isEmpty()) {
            return 0;
        }
        double sum = 0;
        for (double percentError : percentErrors) {
            sum += percentError;
        }
        return sum / percentErrors.size();
    }

    /**
     * Dung lai mot bo vector tu ma tran cosine da do, bang phan tich Cholesky: ma tran cosine cua
     * cac vector don vi la mot ma tran Gram nua xac dinh duong, nen $M = L L^\top$ va cac hang cua
     * $L$ chinh la mot bo vector co cosine tung doi dung bang $M$. Snapshot duoc lam tron $6$ chu
     * so thap phan nen co the lech khoi nua xac dinh duong rat it - cac truong hop tru am duoi
     * nguong nhieu duoc kep ve $0$, va sai so tai tao duoc kiem tra lai sau do.
     */
    private float[][] reconstructVectors(double[][] matrix) {
        int size = matrix.length;
        double[][] lower = new double[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j <= i; j++) {
                double sum = matrix[i][j];
                for (int k = 0; k < j; k++) {
                    sum -= lower[i][k] * lower[j][k];
                }
                if (i == j) {
                    lower[i][j] = Math.sqrt(Math.max(sum, 0.0));
                } else {
                    lower[i][j] = lower[j][j] == 0.0 ? 0.0 : sum / lower[j][j];
                }
            }
        }
        float[][] vectors = new float[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                vectors[i][j] = (float) lower[i][j];
            }
        }
        return vectors;
    }

    /** Sai so lon nhat giua cosine cua cac vector dung lai va ma tran da do. */
    private double maxCosineError(double[][] matrix, float[][] vectors) {
        double max = 0;
        for (int i = 0; i < matrix.length; i++) {
            for (int j = 0; j < matrix.length; j++) {
                max = Math.max(max, Math.abs(cosine(vectors[i], vectors[j]) - matrix[i][j]));
            }
        }
        return max;
    }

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

    private UUID categoryId(int categoryNo) {
        return UUID.fromString(String.format("00000000-0000-4000-a000-%012d", categoryNo));
    }

    private UUID taskId(int taskNo) {
        return UUID.fromString(String.format("00000000-0000-4000-c001-%012d", taskNo));
    }

    private UUID applicationId(int taskNo) {
        return UUID.fromString(String.format("00000000-0000-4000-c002-%012d", taskNo));
    }
}
