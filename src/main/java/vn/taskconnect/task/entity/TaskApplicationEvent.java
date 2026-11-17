package vn.taskconnect.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.task.api.TaskApplicationEventType;
import vn.taskconnect.task.api.TaskApplicationInitiator;

/**
 * 1 moc dang chu y trong vong doi 1 don ung tuyen (yeu cau nguoi dung 2026-10-06) - CHI GHI
 * THEM, khong UPDATE/DELETE dong da co (giong TaskEditEvent/TaskPriceHistory). Nguon du lieu cho
 * banner thong bao tren the ung vien o trang "Chi tiet cong viec" Poster (xem
 * TaskApplicationService.toApplicationResponse). Xem V56__create_task_application_events_table.sql.
 */
@Entity
@Table(name = "task_application_events")
public class TaskApplicationEvent {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30, updatable = false)
    private TaskApplicationEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor", length = 10, updatable = false)
    private TaskApplicationInitiator actor;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "amount", updatable = false)
    private Long amount;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "ref_task_edit_event_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID refTaskEditEventId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TaskApplicationEvent() {
        // JPA
    }

    private static TaskApplicationEvent of(UUID id, UUID applicationId, TaskApplicationEventType eventType,
            TaskApplicationInitiator actor, Long amount, UUID refTaskEditEventId, Instant now) {
        TaskApplicationEvent event = new TaskApplicationEvent();
        event.id = id;
        event.applicationId = applicationId;
        event.eventType = eventType;
        event.actor = actor;
        event.amount = amount;
        event.refTaskEditEventId = refTaskEditEventId;
        event.createdAt = now;
        return event;
    }

    /** Tasker tu ung tuyen moi (TaskApplicationService.apply()). */
    public static TaskApplicationEvent created(UUID id, UUID applicationId, Instant now) {
        return of(id, applicationId, TaskApplicationEventType.CREATED, TaskApplicationInitiator.TASKER, null, null,
                now);
    }

    /**
     * Tasker tu rut don (TaskApplicationService.withdraw()). refTaskEditEventId khac null chi
     * khi rut tu trang thai TIME_CHANGED_NEEDS_RECONFIRM - cho FE hien ly do goi y "gio moi
     * khong phu hop" thay vi bia them 1 tinh nang ly do tu do.
     */
    public static TaskApplicationEvent withdrawn(UUID id, UUID applicationId, UUID refTaskEditEventId, Instant now) {
        return of(id, applicationId, TaskApplicationEventType.WITHDRAWN, TaskApplicationInitiator.TASKER, null,
                refTaskEditEventId, now);
    }

    /** Tasker dong y tiep tuc ung tuyen voi gio moi (TaskApplicationService.reconfirmAfterTimeChange()). */
    public static TaskApplicationEvent timeReconfirmed(UUID id, UUID applicationId, UUID refTaskEditEventId,
            Instant now) {
        return of(id, applicationId, TaskApplicationEventType.TIME_RECONFIRMED, TaskApplicationInitiator.TASKER,
                null, refTaskEditEventId, now);
    }

    /**
     * 1 de xuat gia vua duoc Dong y (TaskPriceNegotiationService.acceptPriceProposal()). actor la
     * BEN DONG Y (luon khac ben de xuat, xem ChatService.acceptPriceProposal) - FE suy ra chieu
     * nguoc lai de ghep cau ("... da dong y de xuat gia cua ban" khi actor=TASKER).
     */
    public static TaskApplicationEvent priceProposalAccepted(UUID id, UUID applicationId,
            TaskApplicationInitiator accepter, long amount, Instant now) {
        return of(id, applicationId, TaskApplicationEventType.PRICE_PROPOSAL_ACCEPTED, accepter, amount, null, now);
    }

    /**
     * Poster vua tu choi 1 de xuat gia cua Tasker khi don dang PENDING (TaskPriceNegotiationService.
     * markPriceProposalRejected()) - amount la muc de xuat bi tu choi, actor luon POSTER.
     */
    public static TaskApplicationEvent priceProposalRejected(UUID id, UUID applicationId, long rejectedAmount,
            Instant now) {
        return of(id, applicationId, TaskApplicationEventType.PRICE_PROPOSAL_REJECTED, TaskApplicationInitiator.POSTER,
                rejectedAmount, null, now);
    }

    /** Id noi bo cua event nay. */
    public UUID getId() {
        return id;
    }

    /** Id don ung tuyen ma event nay thuoc ve. */
    public UUID getApplicationId() {
        return applicationId;
    }

    /** Loai moc. */
    public TaskApplicationEventType getEventType() {
        return eventType;
    }

    /** Ai thuc hien hanh dong sinh ra event nay. */
    public TaskApplicationInitiator getActor() {
        return actor;
    }

    /** Muc gia da chot, chi khac null voi PRICE_PROPOSAL_ACCEPTED. */
    public Long getAmount() {
        return amount;
    }

    /** Lan Poster doi scheduledAt da gay ra event nay, null neu khong lien quan toi doi gio. */
    public UUID getRefTaskEditEventId() {
        return refTaskEditEventId;
    }

    /** Thoi diem xay ra, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
