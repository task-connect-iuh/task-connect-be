package vn.taskconnect.task.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import vn.taskconnect.task.api.TaskApplicationEventType;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.entity.TaskApplicationEvent;
import vn.taskconnect.task.entity.TaskEditEvent;
import vn.taskconnect.task.repository.TaskApplicationEventRepository;
import vn.taskconnect.task.repository.TaskEditEventRepository;

/**
 * Suy ra, cho 1 don dang TIME_CHANGED_NEEDS_RECONFIRM, don dang cho Tasker xac nhan vi nhung ly do nao
 * (2026-11-06, gop xac nhan gio va gia thanh 1 nut "Van nhan viec"). Khong luu them cot nao: doc tu cac
 * moc da co - lan Poster doi gio gan nhat (task_edit_events) va cac moc cua don (task_application_events).
 *
 * <p>Gio con cho khi lan doi SCHEDULED_AT gan nhat xay ra SAU lan Tasker xac nhan gan nhat (TIME_RECONFIRMED)
 * va SAU luc don duoc tao (don tao sau lan doi gio thi da thay gio moi roi). Gia con cho khi Poster tu choi
 * de xuat gia (PRICE_PROPOSAL_REJECTED) SAU lan xac nhan gan nhat va SAU lan hai ben dong y gia gan nhat
 * (PRICE_PROPOSAL_ACCEPTED). Khi het ca hai ly do thi don khong con can xac nhan.
 */
@Component
public class ApplicationReconfirmReasonResolver {

    /** Ket qua suy ra: co con cho xac nhan gio moi va/hoac cho xac nhan viec bi tu choi gia hay khong. */
    public record Reasons(boolean timeChangePending, boolean priceRejectionPending) {
        /** Khong con ly do nao - don co the ve PENDING. */
        public boolean none() {
            return !timeChangePending && !priceRejectionPending;
        }
    }

    private final TaskEditEventRepository editEventRepository;
    private final TaskApplicationEventRepository applicationEventRepository;

    public ApplicationReconfirmReasonResolver(TaskEditEventRepository editEventRepository,
            TaskApplicationEventRepository applicationEventRepository) {
        this.editEventRepository = editEventRepository;
        this.applicationEventRepository = applicationEventRepository;
    }

    /** Suy ra ly do cho xac nhan cua 1 don tu cac moc hien co (doc DB, goi cho tung don dang cho). */
    public Reasons resolve(TaskApplication application) {
        List<TaskApplicationEvent> events = applicationEventRepository
                .findByApplicationIdOrderByCreatedAtAsc(application.getId());
        Instant lastReconfirmedAt = latestOf(events, TaskApplicationEventType.TIME_RECONFIRMED);
        Instant lastAcceptedAt = latestOf(events, TaskApplicationEventType.PRICE_PROPOSAL_ACCEPTED);
        Instant lastRejectedAt = latestOf(events, TaskApplicationEventType.PRICE_PROPOSAL_REJECTED);

        Instant timeFloor = later(application.getCreatedAt(), lastReconfirmedAt);
        Optional<Instant> lastTimeEditAt = editEventRepository
                .findWithScheduledAtChangeOrderByCreatedAtDesc(application.getTaskId(), PageRequest.of(0, 1))
                .stream().findFirst().map(TaskEditEvent::getCreatedAt);
        boolean timePending = lastTimeEditAt.isPresent() && lastTimeEditAt.get().isAfter(timeFloor);

        Instant priceFloor = later(lastReconfirmedAt, lastAcceptedAt);
        boolean pricePending = lastRejectedAt != null && (priceFloor == null || lastRejectedAt.isAfter(priceFloor));
        return new Reasons(timePending, pricePending);
    }

    /** Thoi diem moc moi nhat thuoc loai cho truoc, null neu chua co moc nao loai do. */
    private Instant latestOf(List<TaskApplicationEvent> events, TaskApplicationEventType type) {
        return events.stream().filter(e -> e.getEventType() == type).map(TaskApplicationEvent::getCreatedAt)
                .max(Instant::compareTo).orElse(null);
    }

    /** Thoi diem muon hon trong hai thoi diem, bo qua gia tri null (ca hai null thi tra null). */
    private Instant later(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }
}
