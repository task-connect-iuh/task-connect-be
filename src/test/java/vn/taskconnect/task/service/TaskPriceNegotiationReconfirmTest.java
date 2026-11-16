package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import vn.taskconnect.task.api.TaskApplicationEventType;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.entity.TaskApplicationEvent;
import vn.taskconnect.task.entity.TaskEditEvent;
import vn.taskconnect.task.entity.TaskPriceHistory;
import vn.taskconnect.task.repository.TaskApplicationEventRepository;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskEditEventRepository;
import vn.taskconnect.task.repository.TaskPriceHistoryRepository;
import vn.taskconnect.task.repository.TaskRepository;

/**
 * Unit test cho luong "gop xac nhan gio va gia thanh 1 nut Van nhan viec" (2026-11-06): Poster tu choi de xuat
 * gia thi don PENDING chuyen TIME_CHANGED_NEEDS_RECONFIRM, hai ben dong y gia moi thi tu ve PENDING neu khong
 * con gio cho xac nhan, va ApplicationReconfirmReasonResolver suy ra dung ly do tu cac moc.
 */
class TaskPriceNegotiationReconfirmTest {

    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();
    private static final UUID PRICE_HISTORY_ID = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-06T01:00:00Z");

    private final TaskApplicationRepository applicationRepository = mock(TaskApplicationRepository.class);
    private final TaskRepository taskRepository = mock(TaskRepository.class);
    private final TaskPriceHistoryRepository priceHistoryRepository = mock(TaskPriceHistoryRepository.class);
    private final TaskApplicationEventRepository applicationEventRepository = mock(TaskApplicationEventRepository.class);
    private final TaskEditEventRepository editEventRepository = mock(TaskEditEventRepository.class);
    private final ApplicationReconfirmReasonResolver resolver = mock(ApplicationReconfirmReasonResolver.class);
    private final Clock clock = Clock.fixed(T0.plusSeconds(3600), ZoneOffset.UTC);
    private final TaskPriceNegotiationService service = new TaskPriceNegotiationService(applicationRepository,
            taskRepository, priceHistoryRepository, applicationEventRepository, resolver, clock);

    /** Don PENDING cua Tasker, tao luc T0, dung lam fixture cho cac test. */
    private TaskApplication pendingApplication() {
        TaskApplication application = TaskApplication.submit(APPLICATION_ID, TASK_ID, TASKER_ID, null, null, T0);
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));
        return application;
    }

    /** Task cua POSTER_ID o trang thai cho truoc. */
    private void stubTask(TaskStatus status) {
        Task task = mock(Task.class);
        when(task.getPosterId()).thenReturn(POSTER_ID);
        when(task.getStatus()).thenReturn(status);
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
    }

    /** Dong lich su gia co amount cho truoc. */
    private void stubPriceHistory(long amount) {
        TaskPriceHistory history = mock(TaskPriceHistory.class);
        when(history.getAmount()).thenReturn(amount);
        when(priceHistoryRepository.findById(PRICE_HISTORY_ID)).thenReturn(Optional.of(history));
    }

    /** Poster tu choi de xuat gia cua Tasker: don PENDING sang cho xac nhan va ghi moc PRICE_PROPOSAL_REJECTED. */
    @Test
    void should_markNeedsReconfirmAndRecordEvent_when_posterRejectsTaskerPriceProposal() {
        TaskApplication application = pendingApplication();
        stubTask(TaskStatus.OPEN);
        stubPriceHistory(600_000L);

        boolean changed = service.markPriceProposalRejected(APPLICATION_ID, PRICE_HISTORY_ID, POSTER_ID);

        assertThat(changed).isTrue();
        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);
        verify(applicationEventRepository).save(any(TaskApplicationEvent.class));
    }

    /** Poster doi gio TRUOC (don da cho xac nhan) roi tu choi gia SAU: van ghi moc gia, trang thai giu nguyen. */
    @Test
    void should_recordPriceReasonAndKeepStatus_when_posterRejectsPrice_afterTimeChange() {
        TaskApplication application = pendingApplication();
        application.markTimeChangedNeedsReconfirm(T0.plusSeconds(60));
        stubTask(TaskStatus.OPEN);
        stubPriceHistory(600_000L);

        boolean changed = service.markPriceProposalRejected(APPLICATION_ID, PRICE_HISTORY_ID, POSTER_ID);

        assertThat(changed).isTrue();
        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);
        verify(applicationEventRepository).save(any(TaskApplicationEvent.class));
    }

    /** Tasker tu choi de xuat cua Poster khong lam don doi trang thai. */
    @Test
    void should_notChangeStatus_when_taskerRejectsPosterPriceProposal() {
        TaskApplication application = pendingApplication();
        stubTask(TaskStatus.OPEN);
        stubPriceHistory(600_000L);

        boolean changed = service.markPriceProposalRejected(APPLICATION_ID, PRICE_HISTORY_ID, TASKER_ID);

        assertThat(changed).isFalse();
        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.PENDING);
        verify(applicationEventRepository, never()).save(any(TaskApplicationEvent.class));
    }

    /** Viec da khong con OPEN (vd da giao) thi tu choi gia khong dua don vao trang thai cho xac nhan. */
    @Test
    void should_notChangeStatus_when_taskNoLongerOpen() {
        TaskApplication application = pendingApplication();
        stubTask(TaskStatus.ASSIGNED);
        stubPriceHistory(600_000L);

        assertThat(service.markPriceProposalRejected(APPLICATION_ID, PRICE_HISTORY_ID, POSTER_ID)).isFalse();
        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.PENDING);
    }

    /** Hai ben dong y gia moi khi don cho vi gia va khong con gio cho: don tu ve PENDING. */
    @Test
    void should_returnToPending_when_priceAccepted_andNoTimeChangePending() {
        TaskApplication application = pendingApplication();
        application.markPriceRejectedNeedsReconfirm(T0.plusSeconds(60));
        stubPriceHistoryForAccept(550_000L);
        when(resolver.resolve(application)).thenReturn(new ApplicationReconfirmReasonResolver.Reasons(false, false));

        service.acceptPriceProposal(APPLICATION_ID, PRICE_HISTORY_ID, POSTER_ID);

        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.PENDING);
        assertThat(application.getProposedPrice()).isEqualTo(550_000L);
    }

    /** Dong y gia khi con gio cho xac nhan: don van o trang thai cho, Tasker van phai bam Van nhan viec. */
    @Test
    void should_stayWaiting_when_priceAccepted_butTimeChangeStillPending() {
        TaskApplication application = pendingApplication();
        application.markTimeChangedNeedsReconfirm(T0.plusSeconds(60));
        stubPriceHistoryForAccept(550_000L);
        when(resolver.resolve(application)).thenReturn(new ApplicationReconfirmReasonResolver.Reasons(true, false));

        service.acceptPriceProposal(APPLICATION_ID, PRICE_HISTORY_ID, TASKER_ID);

        assertThat(application.getStatus()).isEqualTo(TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);
        assertThat(application.getProposedPrice()).isEqualTo(550_000L);
    }

    /** Dong lich su gia dung cho luong dong y (accept() tren entity that nen can mot TaskPriceHistory that). */
    private void stubPriceHistoryForAccept(long amount) {
        TaskPriceHistory history = TaskPriceHistory.propose(PRICE_HISTORY_ID, APPLICATION_ID,
                vn.taskconnect.task.api.ChangeType.INITIAL_AGREEMENT, amount, null, TASKER_ID, T0);
        when(priceHistoryRepository.findById(PRICE_HISTORY_ID)).thenReturn(Optional.of(history));
    }

    /** Resolver that (khong mock) cho cac test ly do cho xac nhan duoi day. */
    private ApplicationReconfirmReasonResolver realResolver() {
        return new ApplicationReconfirmReasonResolver(editEventRepository, applicationEventRepository);
    }

    /** Dat lan Poster doi gio gan nhat vao luc cho truoc (null = chua tung doi gio). */
    private void stubLastTimeEdit(Instant createdAt) {
        List<TaskEditEvent> edits = List.of();
        if (createdAt != null) {
            TaskEditEvent edit = mock(TaskEditEvent.class);
            when(edit.getCreatedAt()).thenReturn(createdAt);
            edits = List.of(edit);
        }
        when(editEventRepository.findWithScheduledAtChangeOrderByCreatedAtDesc(TASK_ID, PageRequest.of(0, 1)))
                .thenReturn(edits);
    }

    /** Dat danh sach moc cua don. */
    private void stubEvents(TaskApplicationEvent... events) {
        when(applicationEventRepository.findByApplicationIdOrderByCreatedAtAsc(APPLICATION_ID))
                .thenReturn(List.of(events));
    }

    /** Chi Poster tu choi gia (khong doi gio) -> chi ly do gia. */
    @Test
    void should_reportPriceOnly_when_onlyPriceRejected() {
        TaskApplication application = TaskApplication.submit(APPLICATION_ID, TASK_ID, TASKER_ID, null, null, T0);
        stubLastTimeEdit(null);
        stubEvents(TaskApplicationEvent.priceProposalRejected(UUID.randomUUID(), APPLICATION_ID, 600_000L,
                T0.plusSeconds(120)));

        ApplicationReconfirmReasonResolver.Reasons reasons = realResolver().resolve(application);

        assertThat(reasons.timeChangePending()).isFalse();
        assertThat(reasons.priceRejectionPending()).isTrue();
    }

    /** Lan doi gio SAU khi don duoc tao va chua xac nhan -> ly do gio; lan doi gio TRUOC khi don duoc tao thi khong. */
    @Test
    void should_reportTimeOnly_onlyWhenTimeEditAfterApplicationCreatedAndNotReconfirmed() {
        TaskApplication application = TaskApplication.submit(APPLICATION_ID, TASK_ID, TASKER_ID, null, null, T0);
        stubEvents();

        stubLastTimeEdit(T0.plusSeconds(300));
        assertThat(realResolver().resolve(application).timeChangePending()).isTrue();

        stubLastTimeEdit(T0.minusSeconds(300));
        assertThat(realResolver().resolve(application).timeChangePending()).isFalse();
    }

    /** Gia da duoc hai ben dong y SAU lan tu choi thi het ly do gia; gio van con thi chi con ly do gio. */
    @Test
    void should_clearPriceReason_when_priceAcceptedAfterRejection_whileTimeStillPending() {
        TaskApplication application = TaskApplication.submit(APPLICATION_ID, TASK_ID, TASKER_ID, null, null, T0);
        stubLastTimeEdit(T0.plusSeconds(60));
        stubEvents(
                TaskApplicationEvent.priceProposalRejected(UUID.randomUUID(), APPLICATION_ID, 600_000L,
                        T0.plusSeconds(120)),
                TaskApplicationEvent.priceProposalAccepted(UUID.randomUUID(), APPLICATION_ID,
                        TaskApplicationInitiator.TASKER, 550_000L, T0.plusSeconds(180)));

        ApplicationReconfirmReasonResolver.Reasons reasons = realResolver().resolve(application);

        assertThat(reasons.timeChangePending()).isTrue();
        assertThat(reasons.priceRejectionPending()).isFalse();
    }

    /** Tasker bam Van nhan viec (TIME_RECONFIRMED) xoa ca hai ly do. */
    @Test
    void should_clearAllReasons_when_taskerReconfirmed() {
        TaskApplication application = TaskApplication.submit(APPLICATION_ID, TASK_ID, TASKER_ID, null, null, T0);
        stubLastTimeEdit(T0.plusSeconds(60));
        stubEvents(
                TaskApplicationEvent.priceProposalRejected(UUID.randomUUID(), APPLICATION_ID, 600_000L,
                        T0.plusSeconds(120)),
                TaskApplicationEvent.timeReconfirmed(UUID.randomUUID(), APPLICATION_ID, null, T0.plusSeconds(240)));

        ApplicationReconfirmReasonResolver.Reasons reasons = realResolver().resolve(application);

        assertThat(reasons.none()).isTrue();
        assertThat(TaskApplicationEventType.valueOf("PRICE_PROPOSAL_REJECTED")).isNotNull();
    }
}
