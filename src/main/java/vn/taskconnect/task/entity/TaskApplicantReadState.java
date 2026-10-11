package vn.taskconnect.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Moc "da xem danh sach ung vien toi dau" cua 1 Poster cho 1 task - 1 dong/(taskId, accountId),
 * dung de tinh banner "moi"/"chua xem" tren task_application_events (xem
 * TaskApplicationService.toApplicationResponse). Upsert moi lan Poster roi trang "Chi tiet cong
 * viec" (xem TaskApplicationService.markApplicantsViewed()). Cung mau voi ChatChannelReadState.
 * Xem V57__create_task_applicant_read_states_table.sql.
 */
@Entity
@Table(name = "task_applicant_read_states")
public class TaskApplicantReadState {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "task_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID taskId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "last_read_at", nullable = false)
    private Instant lastReadAt;

    protected TaskApplicantReadState() {
        // JPA
    }

    /** Tao dong moc moi cho 1 cap (task, account) - goi lan dau tien Poster nay roi trang chi tiet task nay. */
    public static TaskApplicantReadState of(UUID id, UUID taskId, UUID accountId, Instant now) {
        TaskApplicantReadState state = new TaskApplicantReadState();
        state.id = id;
        state.taskId = taskId;
        state.accountId = accountId;
        state.lastReadAt = now;
        return state;
    }

    /** Doi moc da xem sang thoi diem moi. */
    public void markReadAt(Instant now) {
        this.lastReadAt = now;
    }

    /** Id noi bo cua dong moc nay. */
    public UUID getId() {
        return id;
    }

    /** Id task ung voi moc nay. */
    public UUID getTaskId() {
        return taskId;
    }

    /** Id tai khoan Poster so huu moc nay. */
    public UUID getAccountId() {
        return accountId;
    }

    /** Thoi diem da xem toi dau. */
    public Instant getLastReadAt() {
        return lastReadAt;
    }
}
