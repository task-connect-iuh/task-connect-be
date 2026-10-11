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
 * Moc "Poster da tung mo trang chi tiet cong viec nay chua" - 1 dong/(taskId, accountId), dung
 * de the cong viec trong danh sach "Viec cua toi" phan biet thong bao chua xem (dam/co dau cham)
 * voi da xem nhung chua xu ly (chu thuong). Upsert moi lan Poster mo trang "Chi tiet cong viec"
 * (xem TaskService.markTaskViewedByPoster()). Cung mau voi TaskApplicantReadState nhung TONG
 * QUAT hon (khong rieng danh sach ung vien). Xem V62__create_task_poster_view_states_table.sql.
 */
@Entity
@Table(name = "task_poster_view_states")
public class TaskPosterViewState {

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

    @Column(name = "viewed_at", nullable = false)
    private Instant viewedAt;

    protected TaskPosterViewState() {
        // JPA
    }

    /** Tao dong moc moi cho 1 cap (task, account) - goi lan dau tien Poster nay mo trang chi tiet task nay. */
    public static TaskPosterViewState of(UUID id, UUID taskId, UUID accountId, Instant now) {
        TaskPosterViewState state = new TaskPosterViewState();
        state.id = id;
        state.taskId = taskId;
        state.accountId = accountId;
        state.viewedAt = now;
        return state;
    }

    /** Doi moc da xem sang thoi diem moi. */
    public void markViewedAt(Instant now) {
        this.viewedAt = now;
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

    /** Thoi diem Poster gan nhat mo trang chi tiet task nay. */
    public Instant getViewedAt() {
        return viewedAt;
    }
}
