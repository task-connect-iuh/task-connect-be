package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.task.api.SuppliesStatus;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.event.TaskExpiredEvent;
import vn.taskconnect.task.api.event.TaskOverdueEvent;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.LocationType;

/** Kiem tra TaskExpiryService (2026-11-13): het han ngay khi khong co ung vien, an han khi co ung vien, bao dung 1 lan, het an han thi dong chat. */
class TaskExpiryServiceTest {

    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();
    private static final Instant SCHEDULED_AT = Instant.parse("2026-11-14T02:00:00Z");
    private static final long GRACE_HOURS = 24;

    private final TaskRepository tasks = mock(TaskRepository.class);
    private final TaskApplicationRepository applications = mock(TaskApplicationRepository.class);
    private final ChatFacade chatFacade = mock(ChatFacade.class);
    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);

    /** Tao service voi dong ho co dinh tai "now" (khong dung @Scheduled/transaction that, goi thang processOne()). */
    private TaskExpiryService serviceAt(Instant now) {
        when(adminFacade.getTaskExpiryGraceHours()).thenReturn(GRACE_HOURS);
        return new TaskExpiryService(tasks, applications, chatFacade, adminFacade, publisher, txManager,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    /** Dung 1 viec OPEN hen luc SCHEDULED_AT va nap vao repository gia lap. */
    private Task openTask() {
        Task task = Task.createOpen(UUID.randomUUID(), POSTER_ID, UUID.randomUUID(), "Sua o cam", "Mo ta",
                "12 Nguyen Hue", new BigDecimal("10.7769000"), new BigDecimal("106.7009000"), LocationType.NHA_RIENG,
                null, SuppliesStatus.FULL, null, 300000L, SCHEDULED_AT, 1, SCHEDULED_AT.minusSeconds(86400));
        when(tasks.findById(task.getId())).thenReturn(Optional.of(task));
        return task;
    }

    /** Dung 1 don PENDING cua TASKER_ID cho viec nay va nap vao repository gia lap. */
    private TaskApplication pendingApplication(Task task) {
        TaskApplication application = TaskApplication.submit(UUID.randomUUID(), task.getId(), TASKER_ID, null, null,
                SCHEDULED_AT.minusSeconds(3600));
        when(applications.findByTaskId(task.getId())).thenReturn(List.of(application));
        return application;
    }

    /** Qua gio hen, khong con don "song" nao: het han ngay (khong cho an han), bao Poster. */
    @Test
    void should_expireImmediately_when_overdueAndNoLiveApplication() {
        Task task = openTask();
        when(applications.findByTaskId(task.getId())).thenReturn(List.of());

        serviceAt(SCHEDULED_AT.plusSeconds(60)).processOne(task.getId(), SCHEDULED_AT.plusSeconds(60));

        assertThat(task.getStatus()).isEqualTo(TaskStatus.EXPIRED);
        assertThat(task.getExpiredAt()).isEqualTo(SCHEDULED_AT.plusSeconds(60));
        ArgumentCaptor<TaskExpiredEvent> event = ArgumentCaptor.forClass(TaskExpiredEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertThat(event.getValue().posterId()).isEqualTo(POSTER_ID);
        assertThat(event.getValue().applicantTaskerIds()).isEmpty();
    }

    /** Qua gio hen, co don dang cho, con trong an han: giu OPEN, bao qua gio hen dung 1 lan (Poster + Tasker). */
    @Test
    void should_notifyOverdueOnce_when_liveApplicationWithinGrace() {
        Task task = openTask();
        pendingApplication(task);
        Instant now = SCHEDULED_AT.plusSeconds(3600);
        TaskExpiryService service = serviceAt(now);

        service.processOne(task.getId(), now);
        service.processOne(task.getId(), now.plusSeconds(300));

        assertThat(task.getStatus()).isEqualTo(TaskStatus.OPEN);
        assertThat(task.getOverdueNotifiedAt()).isEqualTo(now);
        ArgumentCaptor<TaskOverdueEvent> event = ArgumentCaptor.forClass(TaskOverdueEvent.class);
        verify(publisher).publishEvent(event.capture()); // dung 1 lan du quet 2 luot
        assertThat(event.getValue().applicantTaskerIds()).containsExactly(TASKER_ID);
        assertThat(event.getValue().graceHours()).isEqualTo(GRACE_HOURS);
        verify(chatFacade, never()).closeChannelIfExists(any(), any());
    }

    /** Viec GAP (2026-11-15) khong co an han: vua qua gio hen la het han ngay du con don dang cho, khong bao "qua gio hen". */
    @Test
    void should_expireImmediately_when_urgentTaskOverdueWithLiveApplication() {
        Task task = openTask();
        task.applyUrgency(true);
        TaskApplication application = pendingApplication(task);
        Instant now = SCHEDULED_AT.plusSeconds(60);

        serviceAt(now).processOne(task.getId(), now);

        assertThat(task.getStatus()).isEqualTo(TaskStatus.EXPIRED);
        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.CANCELLED);
        verify(chatFacade).closeChannelIfExists(eq(application.getId()), eq(ChatSystemMessages.TASK_EXPIRED));
        ArgumentCaptor<TaskExpiredEvent> event = ArgumentCaptor.forClass(TaskExpiredEvent.class);
        verify(publisher).publishEvent(event.capture()); // chi 1 event het han, KHONG co TaskOverdueEvent
        assertThat(event.getValue().applicantTaskerIds()).containsExactly(TASKER_ID);
    }

    /** Het an han ma chua doi gio: viec EXPIRED, don "song" CANCELLED, kenh chat dong kem SYSTEM message TASK_EXPIRED, bao Tasker bi dong theo. */
    @Test
    void should_expireAndCloseChat_when_graceEnded() {
        Task task = openTask();
        TaskApplication application = pendingApplication(task);
        Instant now = SCHEDULED_AT.plusSeconds(GRACE_HOURS * 3600 + 60);

        serviceAt(now).processOne(task.getId(), now);

        assertThat(task.getStatus()).isEqualTo(TaskStatus.EXPIRED);
        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.CANCELLED);
        verify(chatFacade).closeChannelIfExists(eq(application.getId()), eq(ChatSystemMessages.TASK_EXPIRED));
        ArgumentCaptor<TaskExpiredEvent> event = ArgumentCaptor.forClass(TaskExpiredEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertThat(event.getValue().applicantTaskerIds()).containsExactly(TASKER_ID);
    }

    /** Chua toi gio hen hoac viec khong con OPEN (da ASSIGNED/huy): khong lam gi, khong publish event. */
    @Test
    void should_doNothing_when_notOverdueOrNotOpen() {
        Task future = openTask();
        serviceAt(SCHEDULED_AT.minusSeconds(60)).processOne(future.getId(), SCHEDULED_AT.minusSeconds(60));
        assertThat(future.getStatus()).isEqualTo(TaskStatus.OPEN);

        Task assigned = openTask();
        assigned.assignTo(SCHEDULED_AT.minusSeconds(3600));
        serviceAt(SCHEDULED_AT.plusSeconds(60)).processOne(assigned.getId(), SCHEDULED_AT.plusSeconds(60));
        assertThat(assigned.getStatus()).isEqualTo(TaskStatus.ASSIGNED);

        verify(publisher, never()).publishEvent(any(Object.class));
    }

    /** Poster doi gio hen (tuong lai) sau khi da bao: moc "da bao" reset de lan qua han tiep theo bao lai. */
    @Test
    void should_resetOverdueNotified_when_posterChangesScheduledAt() {
        Task task = openTask();
        task.markOverdueNotified(SCHEDULED_AT.plusSeconds(60));

        task.updateEditableFields(LocationType.NHA_RIENG, null, SuppliesStatus.FULL, null, 300000L,
                SCHEDULED_AT.plusSeconds(7 * 86400), SCHEDULED_AT.plusSeconds(120));

        assertThat(task.getOverdueNotifiedAt()).isNull();
    }
}
