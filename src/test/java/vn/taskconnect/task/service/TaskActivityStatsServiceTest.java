package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.dto.response.ApplicationActivityStatsResponse;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskRepository;

/** Kiem tra cach tinh "ty le nhan viec thanh cong" (Tasker) va "ung tuyen trung binh moi viec" (Poster), 2026-11-11. */
class TaskActivityStatsServiceTest {

    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    private final TaskApplicationRepository applications = mock(TaskApplicationRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final TaskActivityStatsService service = new TaskActivityStatsService(applications, tasks);

    /** 3 don duoc chon tren 8 don co ket qua = 38%; 17 don tren 4 viec da dang = 4,3 don/viec. */
    @Test
    void should_computeRateAndAverage_when_dataExists() {
        when(applications.countTaskerApplicationsByStatuses(eq(ACCOUNT_ID), eq(TaskApplicationInitiator.TASKER),
                eq(List.of(TaskApplicationStatus.ACCEPTED, TaskApplicationStatus.REJECTED,
                        TaskApplicationStatus.REJECTED_AUTO)))).thenReturn(8L);
        when(applications.countTaskerApplicationsByStatuses(eq(ACCOUNT_ID), eq(TaskApplicationInitiator.TASKER),
                eq(List.of(TaskApplicationStatus.ACCEPTED)))).thenReturn(3L);
        when(tasks.countByPosterIdAndStatusNotIn(eq(ACCOUNT_ID), any(Collection.class))).thenReturn(4L);
        when(applications.countApplicationsReceivedByPoster(eq(ACCOUNT_ID), eq(TaskApplicationInitiator.TASKER),
                any(Collection.class))).thenReturn(17L);

        ApplicationActivityStatsResponse stats = service.getStats(ACCOUNT_ID);

        assertThat(stats.taskerDecidedCount()).isEqualTo(8L);
        assertThat(stats.taskerAcceptedCount()).isEqualTo(3L);
        assertThat(stats.taskerSuccessRatePercent()).isEqualTo(38);
        assertThat(stats.posterPublishedTaskCount()).isEqualTo(4L);
        assertThat(stats.posterApplicationCount()).isEqualTo(17L);
        assertThat(stats.posterAvgApplicationsPerTask()).isEqualTo(4.3);
    }

    /** Chua co don nao co ket qua / chua dang viec nao: hai chi so la null (UI hien "—"), khong chia cho 0. */
    @Test
    void should_returnNulls_when_noData() {
        ApplicationActivityStatsResponse stats = service.getStats(ACCOUNT_ID);

        assertThat(stats.taskerSuccessRatePercent()).isNull();
        assertThat(stats.posterAvgApplicationsPerTask()).isNull();
    }
}
