package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.ai.api.AiFacade;
import vn.taskconnect.support.PaperDataCsv;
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
 * Quet nguong similarity (tau) va co mau toi thieu (minSamples) cua
 * {@link TaskPriceSuggestionService}, de do xem hai tham so nay anh huong the nao den viec co
 * dua ra duoc goi y gia hay khong. Khong goi Gemini: {@link AiFacade#embed(String)} duoc stub
 * bang vector dung san co cosine biet truoc (xem {@link PaperDataCsv#vectorWithCosine}), nen
 * ket qua tat dinh va lap lai duoc.
 *
 * <p><b>Nguon du lieu tuong dong.</b> Tap 8 ung vien o day dung lai lan do that duy nhat da
 * ghi lai trong application.yml (2026-09-29, category Dien lanh, mo ta "Ve sinh may lanh bi bam
 * bui"). Ban ghi do CHI luu bon con so chinh xac: 0,8165 (cao nhat), 0,696 (sua tu lanh), 0,656
 * (sua tu dong), va thong tin "6/8 ung vien nam trong khoang 0,70-0,8165, trong do o tau = 0,75
 * chi con 1/8 lot". Vi vay nam ung vien con lai CHI biet la nam trong [0,70; 0,75) - chung duoc
 * dung lai (reconstruct) o cac vi tri 0,702/0,713/0,724/0,735/0,744 de chay duoc phep quet, va
 * moi assert cua test nay chi dua vao bon con so do that cung thong tin ve so luong, KHONG dua
 * vao vi tri cu the cua nam ung vien dung lai do. Bieu do trong bai bao phai danh dau vung
 * (0,696; 0,750) la vung khong xac dinh tu du lieu da ghi.
 */
class TaskPriceSuggestionThresholdTest {

    private static final int EMBEDDING_DIMENSION = 16;
    private static final UUID CATEGORY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-15T03:00:00Z");
    private static final String DRAFT_TITLE = "Ve sinh may lanh bi bam bui";
    private static final String DRAFT_DESCRIPTION = "May lanh chay yeu, co mui, lau chua ve sinh.";

    /**
     * Tam ung vien cua lan do that, theo thu tu giam dan. Gia tri co danh dau "do that" la bon
     * con so duoc ghi lai trong application.yml; cac gia tri con lai chi biet nam trong
     * [0,70; 0,75) - xem Javadoc cua class.
     */
    private static final List<Candidate> CANDIDATES = List.of(
            new Candidate("C1", 0.8165, true),
            new Candidate("C2", 0.744, false),
            new Candidate("C3", 0.735, false),
            new Candidate("C4", 0.724, false),
            new Candidate("C5", 0.713, false),
            new Candidate("C6", 0.702, false),
            new Candidate("C7", 0.696, true),
            new Candidate("C8", 0.656, true));

    private final TaskPriceHistoryRepository priceHistoryRepository = mock(TaskPriceHistoryRepository.class);
    private final TaskApplicationRepository applicationRepository = mock(TaskApplicationRepository.class);
    private final TaskRepository taskRepository = mock(TaskRepository.class);
    private final UserFacade userFacade = mock(UserFacade.class);
    private final AiFacade aiFacade = mock(AiFacade.class);

    @Test
    void should_returnUnavailable_when_thresholdIsPointSevenFive() {
        // Khang dinh nay chi dua vao du lieu do that: o tau = 0,75 chi 1/8 ung vien lot, duoi
        // minSamples = 5 nen khong co goi y. Khong phu thuoc vi tri cua cac ung vien dung lai.
        TaskPriceSuggestionResponse response = suggestWith(0.75, 5, 10);

        assertThat(response.available()).isFalse();
        assertThat(response.sampleSize()).isZero();
    }

    @Test
    void should_returnSuggestionFromSixSamples_when_thresholdIsPointSeventy() {
        // O tau = 0,70 co 6/8 ung vien lot (du lieu do that), vuot minSamples = 5 nen co goi y.
        TaskPriceSuggestionResponse response = suggestWith(0.70, 5, 10);

        assertThat(response.available()).isTrue();
        assertThat(response.sampleSize()).isEqualTo(6);
    }

    @Test
    void should_capSampleSizeAtTopK_when_moreCandidatesPassThreshold() {
        // Ha tau xuong 0,60 cho ca 8 ung vien lot, nhung topK = 3 nen median chi tinh tu 3 ung
        // vien tuong dong nhat - kiem tra buoc cat topK co that su chan, khong chi co trong Javadoc.
        TaskPriceSuggestionResponse response = suggestWith(0.60, 5, 3);

        assertThat(response.available()).isTrue();
        assertThat(response.sampleSize()).isEqualTo(3);
    }

    @Test
    void should_recordThresholdSweep_when_thresholdVariesFromPointSixToPointEightFive() {
        // Quet tau tren luoi buoc 0,01. Co y chon cac vi tri ung vien KHONG trung diem luoi nao
        // de khong co truong hop so sanh ">= nguong" roi vao sai so dau phay dong cua float.
        List<String> rows = new ArrayList<>();
        for (int step = 60; step <= 85; step++) {
            double threshold = step / 100.0;
            TaskPriceSuggestionResponse response = suggestWith(threshold, 5, 10);
            long passed = CANDIDATES.stream().filter(c -> c.similarity() >= threshold).count();
            rows.add(String.format("%.2f,%d,%d,%s", threshold, passed, response.sampleSize(),
                    response.available() ? "1" : "0"));
        }
        PaperDataCsv.write("price-threshold-sweep.csv", "threshold,passed,sample_size,available", rows);

        // Hai dau moc do that: 0,70 cho 6 ung vien, 0,75 cho 1 ung vien.
        assertThat(rows).contains("0.70,6,6,1");
        assertThat(rows).contains("0.75,1,0,0");
    }

    @Test
    void should_recordMinSamplesSweep_when_minSamplesVariesFromOneToTen() {
        // Giu tau = 0,70 (gia tri dang dung) va quet minSamples, de thay minSamples quyet dinh
        // nguong "co goi y hay khong" doc lap voi tau.
        List<String> rows = new ArrayList<>();
        for (int minSamples = 1; minSamples <= 10; minSamples++) {
            TaskPriceSuggestionResponse response = suggestWith(0.70, minSamples, 10);
            rows.add(String.format("%d,%d,%s", minSamples, response.sampleSize(),
                    response.available() ? "1" : "0"));
        }
        PaperDataCsv.write("price-minsamples-sweep.csv", "min_samples,sample_size,available", rows);

        // Voi 6 ung vien lot o tau = 0,70: minSamples <= 6 thi co goi y, tu 7 tro len thi khong.
        assertThat(rows).contains("6,6,1");
        assertThat(rows).contains("7,0,0");
    }

    /**
     * Dung mot {@link TaskPriceSuggestionService} voi bo tham so cho truoc roi goi suggestPrice()
     * tren cung mot tap 8 ung vien. Tach rieng ra day de cac phep quet chi khac nhau o tham so.
     */
    private TaskPriceSuggestionResponse suggestWith(double threshold, int minSamples, int topK) {
        stubRepositories();
        TaskPriceSuggestionService service = new TaskPriceSuggestionService(priceHistoryRepository,
                applicationRepository, taskRepository, userFacade, aiFacade,
                new TaskPriceSuggestionProperties(threshold, minSamples, topK));
        return service.suggestPrice(new SuggestTaskPriceRequest(CATEGORY_ID, DRAFT_TITLE, DRAFT_DESCRIPTION));
    }

    /**
     * Dung du lieu gia lap: 8 task da chot gia trong cung category, moi task mot don ung tuyen va
     * mot dong lich su gia da duoc dong y. Embedding duoc stub theo noi dung van ban, nen moi ung
     * vien co cosine dung bang gia tri khai bao trong {@link #CANDIDATES}.
     */
    private void stubRepositories() {
        when(userFacade.listActiveServiceCategories()).thenReturn(List.of(new ServiceCategorySummary(
                CATEGORY_ID, "DIEN_LANH", "Dien lanh", "Sua chua, ve sinh may lanh, tu lanh", "may lanh", 0)));

        List<TaskPriceHistory> histories = new ArrayList<>();
        List<TaskApplication> applications = new ArrayList<>();
        List<Task> tasks = new ArrayList<>();
        Map<String, float[]> vectorByText = new LinkedHashMap<>();
        vectorByText.put(DRAFT_TITLE + ". " + DRAFT_DESCRIPTION, PaperDataCsv.axisVector(EMBEDDING_DIMENSION));

        for (int i = 0; i < CANDIDATES.size(); i++) {
            Candidate candidate = CANDIDATES.get(i);
            UUID taskId = UUID.randomUUID();
            UUID applicationId = UUID.randomUUID();
            String title = candidate.label();
            String description = "Mo ta cong viec " + candidate.label();

            tasks.add(Task.createOpen(taskId, UUID.randomUUID(), CATEGORY_ID, title, description,
                    "Dia chi " + candidate.label(), new BigDecimal("10.7769"), new BigDecimal("106.7009"),
                    LocationType.NHA_RIENG, null, SuppliesStatus.UNKNOWN, null, 500_000L, NOW, 1, NOW));
            applications.add(TaskApplication.submit(applicationId, taskId, UUID.randomUUID(), null, null, NOW));

            TaskPriceHistory history = TaskPriceHistory.propose(UUID.randomUUID(), applicationId,
                    ChangeType.INITIAL_AGREEMENT, 200_000L + i * 50_000L, null, UUID.randomUUID(), NOW);
            history.accept(UUID.randomUUID(), NOW);
            histories.add(history);

            // Chieu vuong goc khac nhau cho moi ung vien, de 8 vector khac nhau that chu khong chi
            // khac cosine - giong tinh huong that la cac mo ta khac nhau.
            vectorByText.put(title + ". " + description,
                    PaperDataCsv.vectorWithCosine(candidate.similarity(), i + 1, EMBEDDING_DIMENSION));
        }

        when(priceHistoryRepository.findByAcceptedAtIsNotNull()).thenReturn(histories);
        when(applicationRepository.findAllById(any())).thenReturn(applications);
        when(taskRepository.findAllById(any())).thenReturn(tasks);
        when(aiFacade.embed(any())).thenAnswer(invocation -> {
            float[] vector = vectorByText.get(invocation.getArgument(0, String.class));
            return vector == null ? Optional.empty() : Optional.of(vector);
        });
    }

    /**
     * Mot ung vien cua lan do that.
     *
     * @param label nhan de nhan dien trong CSV
     * @param similarity cosine similarity so voi ban nhap
     * @param measured true neu day la con so duoc ghi lai chinh xac trong application.yml, false
     *                 neu chi biet no nam trong [0,70; 0,75) va gia tri nay la gia tri dung lai
     */
    private record Candidate(String label, double similarity, boolean measured) {
    }
}
