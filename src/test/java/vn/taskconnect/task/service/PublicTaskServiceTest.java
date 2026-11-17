package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.task.api.SuppliesStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.dto.response.PublicTaskItemResponse;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.LocationType;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;

/** Kiem tra che do khach (2026-11-12): DTO khong lo vi tri/Poster, loc tu khoa, tran so dong, chi hien viec OPEN. */
class PublicTaskServiceTest {

    private static final UUID CATEGORY_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-12T03:00:00Z");

    private final TaskRepository tasks = mock(TaskRepository.class);
    private final UserFacade userFacade = mock(UserFacade.class);
    // Dong ho co dinh truoc gio hen (NOW) 1 gio de moi viec trong test deu "chua qua gio hen".
    private final Clock clock = Clock.fixed(NOW.minusSeconds(3600), ZoneOffset.UTC);
    private final PublicTaskService service = new PublicTaskService(tasks, userFacade, clock);

    /** Dung 1 viec OPEN day du thong tin nhay cam (dia chi, toa do, ghi chu, Poster) de kiem tra khong cai nao lot ra. */
    private Task task(String title) {
        return Task.createOpen(UUID.randomUUID(), POSTER_ID, CATEGORY_ID, title, "Mo ta " + title,
                "12 Nguyen Hue, Quan 1", new BigDecimal("10.7769000"), new BigDecimal("106.7009000"),
                LocationType.NHA_RIENG, "Cong sau, ma cua 1234", SuppliesStatus.FULL, "Tu mang day dien", 300000L, NOW,
                1, NOW);
    }

    /** Gia lap danh sach danh muc dang hoat dong de dich categoryId -> ten. */
    private void stubCategories() {
        when(userFacade.listActiveServiceCategories()).thenReturn(
                List.of(new ServiceCategorySummary(CATEGORY_ID, "ELECTRIC", "Dien", "mo ta", "dien", 0)));
    }

    /** Whitelist: DTO khach CHI co dung cac truong an toan - them truong moi vao record phai sua test nay co chu y. */
    @Test
    void should_exposeOnlyWhitelistedFields_when_buildingGuestDto() {
        Set<String> components = Arrays.stream(PublicTaskItemResponse.class.getRecordComponents())
                .map(RecordComponent::getName).collect(java.util.stream.Collectors.toSet());

        assertThat(components).containsExactlyInAnyOrder("id", "categoryId", "categoryName", "title", "description",
                "suppliesStatus", "budgetAmount", "scheduledAt", "createdAt");
    }

    /** Danh sach: map dung truong, gan ten danh muc, khong tra du lieu vi tri/Poster. */
    @Test
    void should_mapSafeFieldsAndCategoryName_when_listingOpenTasks() {
        stubCategories();
        Task source = task("Sua o cam");
        when(tasks.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN)).thenReturn(List.of(source));

        List<PublicTaskItemResponse> result = service.listOpenTasks(null, null);

        assertThat(result).hasSize(1);
        PublicTaskItemResponse item = result.get(0);
        assertThat(item.id()).isEqualTo(source.getId());
        assertThat(item.title()).isEqualTo("Sua o cam");
        assertThat(item.categoryName()).isEqualTo("Dien");
        assertThat(item.budgetAmount()).isEqualTo(300000L);
        assertThat(item.suppliesStatus()).isEqualTo(SuppliesStatus.FULL);
        assertThat(item.toString()).doesNotContain("Nguyen Hue").doesNotContain("10.77").doesNotContain("1234")
                .doesNotContain(POSTER_ID.toString());
    }

    /** Co categoryId thi dung query theo danh muc, khong dung query toan bo. */
    @Test
    void should_useCategoryQuery_when_categoryIdGiven() {
        stubCategories();
        when(tasks.findByStatusAndCategoryIdOrderByCreatedAtDesc(TaskStatus.OPEN, CATEGORY_ID))
                .thenReturn(List.of(task("Thay bong den")));

        assertThat(service.listOpenTasks(CATEGORY_ID, null)).hasSize(1);
        verify(tasks, never()).findByStatusOrderByCreatedAtDesc(any());
    }

    /** Loc tu khoa khong phan biet hoa thuong, chi tren tieu de. */
    @Test
    void should_filterByKeywordCaseInsensitive_when_keywordGiven() {
        stubCategories();
        when(tasks.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN))
                .thenReturn(List.of(task("Sua May Lanh"), task("Thay bong den")));

        List<PublicTaskItemResponse> result = service.listOpenTasks(null, "  may lanh ");

        assertThat(result).extracting(PublicTaskItemResponse::title).containsExactly("Sua May Lanh");
    }

    /** Tran so dong: khong tra qua MAX_RESULTS du co nhieu viec hon. */
    @Test
    void should_capResults_when_moreThanMaxOpenTasks() {
        stubCategories();
        List<Task> many = new ArrayList<>();
        for (int i = 0; i < PublicTaskService.MAX_RESULTS + 15; i++) {
            many.add(task("Viec " + i));
        }
        when(tasks.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN)).thenReturn(many);

        assertThat(service.listOpenTasks(null, null)).hasSize(PublicTaskService.MAX_RESULTS);
    }

    /** Viec da qua gio hen (con OPEN, cho het an han) khong hien cho khach: loai khoi danh sach, chi tiet TASK_NOT_FOUND (2026-11-13). */
    @Test
    void should_hideOverdueTask_when_scheduledAtHasPassed() {
        stubCategories();
        Task overdue = task("Viec qua gio");
        // Dong ho sau gio hen 1 phut -> task(...) (hen luc NOW) da qua gio.
        PublicTaskService lateService = new PublicTaskService(tasks, userFacade,
                Clock.fixed(NOW.plusSeconds(60), ZoneOffset.UTC));
        when(tasks.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN)).thenReturn(List.of(overdue));
        when(tasks.findByIdAndStatus(overdue.getId(), TaskStatus.OPEN)).thenReturn(Optional.of(overdue));

        assertThat(lateService.listOpenTasks(null, null)).isEmpty();
        assertThatThrownBy(() -> lateService.getOpenTask(overdue.getId())).isInstanceOf(BusinessException.class);
    }

    /** Khong co viec nao: tra rong, khong can goi danh muc. */
    @Test
    void should_returnEmpty_when_noOpenTasks() {
        when(tasks.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN)).thenReturn(List.of());

        assertThat(service.listOpenTasks(null, null)).isEmpty();
        verify(userFacade, never()).listActiveServiceCategories();
    }

    /** Chi tiet: viec OPEN tra duoc; viec khong con OPEN (hoac khong ton tai) la TASK_NOT_FOUND. */
    @Test
    void should_returnDetail_when_open_andThrowNotFound_when_notOpen() {
        stubCategories();
        Task open = task("Sua voi nuoc");
        UUID missing = UUID.randomUUID();
        when(tasks.findByIdAndStatus(open.getId(), TaskStatus.OPEN)).thenReturn(Optional.of(open));
        when(tasks.findByIdAndStatus(missing, TaskStatus.OPEN)).thenReturn(Optional.empty());

        assertThat(service.getOpenTask(open.getId()).title()).isEqualTo("Sua voi nuoc");
        assertThatThrownBy(() -> service.getOpenTask(missing)).isInstanceOf(BusinessException.class);
    }
}
