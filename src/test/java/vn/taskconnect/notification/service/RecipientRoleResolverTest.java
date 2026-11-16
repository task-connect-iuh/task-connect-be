package vn.taskconnect.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.NotificationType;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.dto.TaskApplicationParties;
import vn.taskconnect.task.api.dto.TaskSummary;

/** Xac dinh vai tro nguoi nhan thong bao (V100): loai co dinh 1 phia va loai gui ca 2 phia. */
class RecipientRoleResolverTest {

    private TaskFacade taskFacade;
    private RecipientRoleResolver resolver;

    private final UUID posterId = UUID.randomUUID();
    private final UUID taskerId = UUID.randomUUID();
    private final UUID taskId = UUID.randomUUID();
    private final UUID applicationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        taskFacade = mock(TaskFacade.class);
        resolver = new RecipientRoleResolver(taskFacade);
    }

    @Test
    void should_returnFixedRole_without_lookup_when_typeIsOneSided() {
        assertThat(resolver.resolve(NotificationType.TASK_APPLICATION_CREATED, posterId, taskId, applicationId))
                .isEqualTo(NotificationRecipientRole.POSTER);
        assertThat(resolver.resolve(NotificationType.TASK_ASSIGNED, taskerId, taskId, applicationId))
                .isEqualTo(NotificationRecipientRole.TASKER);
        assertThat(resolver.resolve(NotificationType.KYC_APPROVED, taskerId, null, null))
                .isEqualTo(NotificationRecipientRole.TASKER);
        verifyNoInteractions(taskFacade);
    }

    @Test
    void should_compareWithTaskPoster_when_typeIsSentToBothSides() {
        when(taskFacade.findTask(taskId)).thenReturn(Optional.of(task()));

        assertThat(resolver.resolve(NotificationType.TASK_CLOSED, posterId, taskId, null))
                .isEqualTo(NotificationRecipientRole.POSTER);
        assertThat(resolver.resolve(NotificationType.TASK_CLOSED, taskerId, taskId, null))
                .isEqualTo(NotificationRecipientRole.TASKER);
    }

    @Test
    void should_lookupViaApplication_when_taskIdMissing() {
        when(taskFacade.getApplicationParties(applicationId)).thenReturn(Optional.of(parties()));

        assertThat(resolver.resolve(NotificationType.REVIEW_RECEIVED, posterId, null, applicationId))
                .isEqualTo(NotificationRecipientRole.POSTER);
        assertThat(resolver.resolve(NotificationType.REVIEW_RECEIVED, taskerId, null, applicationId))
                .isEqualTo(NotificationRecipientRole.TASKER);
    }

    @Test
    void should_returnNull_when_lookupFails() {
        when(taskFacade.findTask(taskId)).thenReturn(Optional.empty());

        assertThat(resolver.resolve(NotificationType.PRICE_PROPOSAL_CREATED, posterId, taskId, null)).isNull();
    }

    /** Task toi thieu chi can posterId dung. */
    private TaskSummary task() {
        return new TaskSummary(taskId, posterId, UUID.randomUUID(), null, "Sua voi nuoc", "", "", null, null, null,
                null);
    }

    /** Don ung tuyen toi thieu chi can posterId dung. */
    private TaskApplicationParties parties() {
        return new TaskApplicationParties(applicationId, taskId, "Sua voi nuoc", posterId, "A", null, taskerId, "B",
                null, null, null, null);
    }
}
