package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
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
 * Do CHI PHI QUOTA cua mot lan goi y gia: dem so lan {@link AiFacade#embed(String)} that su bi
 * goi khi so ban ghi gia da chot trong category tang len.
 *
 * <p>Ly do can do: {@link TaskPriceSuggestionService} goi embed() cho TUNG ung vien, ngay trong
 * vong lap, va KHONG cache ket qua (quyet dinh da ghi trong Javadoc cua service do). Vi vay chi
 * phi moi lan goi y tang tuyen tinh theo luong du lieu da tich luy, trong khi quota embedding
 * mot ngay la co dinh (ai.embedding.daily-quota, mac dinh 1000). He qua la cang nhieu du lieu thi
 * so lan goi y dung duoc moi ngay cang it - day la mot gioi han thiet ke, khong phai loi chay.
 *
 * <p>Test nay chi DO va GHI LAI con so, khong khang dinh con so do la tot hay xau.
 */
class TaskPriceSuggestionQuotaCostTest {

    private static final int EMBEDDING_DIMENSION = 16;
    private static final UUID CATEGORY_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-15T03:00:00Z");
    /** Gia tri mac dinh cua ai.embedding.daily-quota trong application.yml. */
    private static final int EMBEDDING_DAILY_QUOTA = 1_000;
    /** Cac quy mo du lieu duoc do - so ban ghi gia DA CHOT trong dung mot category. */
    private static final List<Integer> DATASET_SIZES = List.of(5, 10, 20, 30, 50, 75, 100, 150, 200);

    private final TaskPriceHistoryRepository priceHistoryRepository = mock(TaskPriceHistoryRepository.class);
    private final TaskApplicationRepository applicationRepository = mock(TaskApplicationRepository.class);
    private final TaskRepository taskRepository = mock(TaskRepository.class);
    private final UserFacade userFacade = mock(UserFacade.class);

    @Test
    void should_callEmbedOncePerCandidatePlusOneForDraft_when_suggestingPrice() {
        // Dau moc co ban cua phep do: chi phi mot lan goi y = N (ung vien) + 1 (ban nhap).
        AtomicInteger embedCalls = new AtomicInteger();
        TaskPriceSuggestionResponse response = suggestWithDatasetSize(20, embedCalls);

        assertThat(response.available()).isTrue();
        assertThat(embedCalls.get()).isEqualTo(21);
    }

    @Test
    void should_recordEmbeddingCostCurve_when_datasetSizeGrows() {
        List<String> rows = new ArrayList<>();
        for (int size : DATASET_SIZES) {
            AtomicInteger embedCalls = new AtomicInteger();
            suggestWithDatasetSize(size, embedCalls);
            int callsPerRequest = embedCalls.get();
            // So lan goi y toi da trong mot ngay neu KHONG co nguon tieu thu quota embedding nao
            // khac - day la tran tren, thuc te con thap hon vi Matching cung dung chung quota.
            int maxRequestsPerDay = EMBEDDING_DAILY_QUOTA / callsPerRequest;
            rows.add(String.format("%d,%d,%d", size, callsPerRequest, maxRequestsPerDay));
        }
        PaperDataCsv.write("price-embedding-cost.csv", "dataset_size,embed_calls_per_request,max_requests_per_day",
                rows);

        // Hai dau moc doc duoc tu CSV: 20 ban ghi -> 21 luot/lan -> 47 lan/ngay;
        // 200 ban ghi -> 201 luot/lan -> 4 lan/ngay.
        assertThat(rows).contains("20,21,47");
        assertThat(rows).contains("200,201,4");
    }

    @Test
    void should_notCallEmbedForCandidates_when_noAcceptedPriceExistsInCategory() {
        // Ca truong hop khong co du lieu: service phai tra unavailable va KHONG ton mot luot
        // embed nao - quan trong vi day la trang thai cua mot category moi mo.
        AtomicInteger embedCalls = new AtomicInteger();
        when(userFacade.listActiveServiceCategories()).thenReturn(List.of(category()));
        when(priceHistoryRepository.findByAcceptedAtIsNotNull()).thenReturn(List.of());
        AiFacade aiFacade = countingAiFacade(embedCalls);

        TaskPriceSuggestionService service = new TaskPriceSuggestionService(priceHistoryRepository,
                applicationRepository, taskRepository, userFacade, aiFacade,
                new TaskPriceSuggestionProperties(0.70, 5, 10));
        TaskPriceSuggestionResponse response = service.suggestPrice(
                new SuggestTaskPriceRequest(CATEGORY_ID, "Ban nhap", "Mo ta ban nhap"));

        assertThat(response.available()).isFalse();
        assertThat(embedCalls.get()).isZero();
    }

    /**
     * Chay mot lan goi y gia voi {@code datasetSize} ban ghi gia da chot trong category, dem so
     * luot embed() vao {@code embedCalls}. Moi ung vien duoc gan cosine 0,80 de tat ca deu vuot
     * nguong - phep do nay quan tam so LUOT GOI, khong quan tam ket qua loc.
     */
    private TaskPriceSuggestionResponse suggestWithDatasetSize(int datasetSize, AtomicInteger embedCalls) {
        when(userFacade.listActiveServiceCategories()).thenReturn(List.of(category()));

        List<TaskPriceHistory> histories = new ArrayList<>();
        List<TaskApplication> applications = new ArrayList<>();
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < datasetSize; i++) {
            UUID taskId = UUID.randomUUID();
            UUID applicationId = UUID.randomUUID();
            tasks.add(Task.createOpen(taskId, UUID.randomUUID(), CATEGORY_ID, "Task " + i, "Mo ta " + i,
                    "Dia chi " + i, new BigDecimal("10.7769"), new BigDecimal("106.7009"),
                    LocationType.NHA_RIENG, null, SuppliesStatus.UNKNOWN, null, 500_000L, NOW, 1, NOW));
            applications.add(TaskApplication.submit(applicationId, taskId, UUID.randomUUID(), null, null, NOW));
            TaskPriceHistory history = TaskPriceHistory.propose(UUID.randomUUID(), applicationId,
                    ChangeType.INITIAL_AGREEMENT, 300_000L + i * 1_000L, null, UUID.randomUUID(), NOW);
            history.accept(UUID.randomUUID(), NOW);
            histories.add(history);
        }

        when(priceHistoryRepository.findByAcceptedAtIsNotNull()).thenReturn(histories);
        when(applicationRepository.findAllById(any())).thenReturn(applications);
        when(taskRepository.findAllById(any())).thenReturn(tasks);

        TaskPriceSuggestionService service = new TaskPriceSuggestionService(priceHistoryRepository,
                applicationRepository, taskRepository, userFacade, countingAiFacade(embedCalls),
                new TaskPriceSuggestionProperties(0.70, 5, 10));
        return service.suggestPrice(new SuggestTaskPriceRequest(CATEGORY_ID, "Ban nhap", "Mo ta ban nhap"));
    }

    /**
     * {@link AiFacade} gia lap chi phuc vu dem: moi lan embed() duoc goi thi tang bo dem va tra
     * ve mot vector co cosine 0,80 so voi vector truc, du de moi ung vien vuot nguong 0,70.
     */
    private AiFacade countingAiFacade(AtomicInteger embedCalls) {
        AiFacade aiFacade = mock(AiFacade.class);
        when(aiFacade.embed(any())).thenAnswer(invocation -> {
            int index = embedCalls.incrementAndGet();
            if (index == 1) {
                return Optional.of(PaperDataCsv.axisVector(EMBEDDING_DIMENSION));
            }
            return Optional.of(PaperDataCsv.vectorWithCosine(0.80, 1 + index % (EMBEDDING_DIMENSION - 1),
                    EMBEDDING_DIMENSION));
        });
        return aiFacade;
    }

    /** Category dung chung cho moi phep do trong class nay. */
    private ServiceCategorySummary category() {
        return new ServiceCategorySummary(CATEGORY_ID, "DIEN_LANH", "Dien lanh",
                "Sua chua, ve sinh may lanh, tu lanh", "may lanh", 0);
    }
}
