package vn.taskconnect.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.task.api.ExtraCostBatchStatus;
import vn.taskconnect.task.api.ExtraCostWithdrawReason;

/**
 * Mot lan Tasker dang chi phi phat sinh (task_extra_cost_batches, co the gom nhieu khoan - xem
 * TaskExtraCostItem), xem V50. Chi dung khi booking cua application nay chon FULL_ESCROW (quyet
 * dinh nguoi dung 2026-10-02, kiem tra o TaskExtraCostService.submit, khong validate lai trong
 * entity - cung convention voi Task.java/TaskApplication.java).
 *
 * <p>Mo hinh "khoang gia + xac nhan" (yeu cau nguoi dung 2026-10-29, kieu Instacart/Grab mua ho) -
 * totalAmount cu (gia chinh xac luc dang) tach thanh totalMinAmount/totalMaxAmount (khoang Poster
 * duyet o approve(), CHUA mat tien) va totalAmount moi (CHI co gia tri khi CONFIRMED, = tong gia
 * THUC TE tu confirmPrice()). Xem Javadoc approve()/confirmPrice()/withdraw() ben duoi.
 */
@Entity
@Table(name = "task_extra_cost_batches")
public class TaskExtraCostBatch {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "batch_no", nullable = false, updatable = false)
    private int batchNo;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExtraCostBatchStatus status;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "total_amount")
    private Long totalAmount;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "total_min_amount", nullable = false, updatable = false)
    private long totalMinAmount;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "total_max_amount", nullable = false, updatable = false)
    private long totalMaxAmount;

    @Column(name = "note", length = 500, updatable = false)
    private String note;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "submitted_by_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID submittedByAccountId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "reviewed_by_account_id", columnDefinition = "BINARY(16)")
    private UUID reviewedByAccountId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "confirm_deadline_at")
    private Instant confirmDeadlineAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "withdraw_reason_code", length = 50)
    private ExtraCostWithdrawReason withdrawReasonCode;

    @Column(name = "withdraw_reason_note", length = 500)
    private String withdrawReasonNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Thoi han Tasker phai xac nhan gia thuc te sau khi duoc duyet - xem approve(). */
    private static final Duration CONFIRM_WINDOW = Duration.ofHours(6);

    protected TaskExtraCostBatch() {
        // JPA
    }

    /** Tasker dang 1 batch chi phi phat sinh moi - luon bat dau PENDING, voi KHOANG GIA uoc luong (tong min/max tu cac item). batchNo tinh san boi TaskExtraCostService (dem theo application). */
    public static TaskExtraCostBatch submit(UUID id, int batchNo, UUID applicationId, long totalMinAmount,
            long totalMaxAmount, String note, UUID submittedByAccountId, Instant now) {
        TaskExtraCostBatch batch = new TaskExtraCostBatch();
        batch.id = id;
        batch.batchNo = batchNo;
        batch.applicationId = applicationId;
        batch.status = ExtraCostBatchStatus.PENDING;
        batch.totalMinAmount = totalMinAmount;
        batch.totalMaxAmount = totalMaxAmount;
        batch.note = note;
        batch.submittedByAccountId = submittedByAccountId;
        batch.submittedAt = now;
        batch.createdAt = now;
        batch.updatedAt = now;
        return batch;
    }

    /**
     * Poster dong y KHOANG GIA de xuat - CHUA cong vao requiredTotal, CHUA mat tien (xem Javadoc
     * class). Mo "cua so" 6h de Tasker di mua roi confirmPrice() - qua han ma chua confirm thi
     * lazy-EXPIRED (xem TaskExtraCostService.buildSummary()). Chi goi khi dang PENDING.
     */
    public void approve(UUID reviewerAccountId, Instant now) {
        this.status = ExtraCostBatchStatus.APPROVED;
        this.reviewedByAccountId = reviewerAccountId;
        this.reviewedAt = now;
        this.confirmDeadlineAt = now.plus(CONFIRM_WINDOW);
        this.updatedAt = now;
    }

    /** Poster tu choi batch nay - khong tinh vao requiredTotal. Chi goi khi dang PENDING. */
    public void reject(UUID reviewerAccountId, Instant now) {
        this.status = ExtraCostBatchStatus.REJECTED;
        this.reviewedByAccountId = reviewerAccountId;
        this.reviewedAt = now;
        this.updatedAt = now;
    }

    /**
     * Tasker xac nhan gia THUC TE sau khi mua (tong actualAmount cua tung item, da validate nam
     * trong khoang da duyet o TaskExtraCostService.confirmPrice()) - chuyen CONFIRMED, tu day moi
     * cong vao requiredTotal/duoc Poster thanh toan. Chi goi khi dang APPROVED va chua qua
     * confirmDeadlineAt (kiem tra o service, entity khong tu kiem tra deadline).
     */
    public void confirmPrice(long totalActualAmount, Instant now) {
        this.status = ExtraCostBatchStatus.CONFIRMED;
        this.totalAmount = totalActualAmount;
        this.confirmedAt = now;
        this.updatedAt = now;
    }

    /**
     * Tasker tu thu hoi batch do chinh minh dang. Goi duoc khi dang PENDING (reasonCode tuy chon,
     * giu hanh vi cu) hoac dang APPROVED (gia thuc te lech khoang da duyet - reasonCode BAT BUOC,
     * neu OTHER thi reasonNote cung bat buoc, validate o TaskExtraCostService.withdraw()).
     */
    public void withdraw(ExtraCostWithdrawReason reasonCode, String reasonNote, Instant now) {
        this.status = ExtraCostBatchStatus.WITHDRAWN;
        this.withdrawReasonCode = reasonCode;
        this.withdrawReasonNote = reasonNote;
        this.withdrawnAt = now;
        this.updatedAt = now;
    }

    /**
     * Lazy-revert ve EXPIRED (khong co job nen rieng, xem Javadoc TaskExtraCostService.buildSummary())
     * - dung cho 2 truong hop: (1) dang APPROVED ma qua confirmDeadlineAt chua confirmPrice();
     * (2) dang CONFIRMED ma phien "Nap" lien quan het han chua thanh toan (quyet dinh nguoi dung
     * 2026-10-14).
     */
    public void expire(Instant now) {
        this.status = ExtraCostBatchStatus.EXPIRED;
        this.updatedAt = now;
    }

    /** Id noi bo cua batch nay. */
    public UUID getId() {
        return id;
    }

    /** So thu tu hien thi, tinh rieng theo tung application (vd "Phat sinh #2"). */
    public int getBatchNo() {
        return batchNo;
    }

    /** Id don ung tuyen (da duoc chon o UC11) ma batch nay thuoc ve. */
    public UUID getApplicationId() {
        return applicationId;
    }

    /** Trang thai hien tai cua batch. */
    public ExtraCostBatchStatus getStatus() {
        return status;
    }

    /** Tong tien THUC TE cua batch - chi co gia tri khi CONFIRMED (= tong actualAmount), null truoc do. */
    public Long getTotalAmount() {
        return totalAmount;
    }

    /** Tong gia THAP NHAT uoc luong (cache = SUM(items.minAmount) luc dang). */
    public long getTotalMinAmount() {
        return totalMinAmount;
    }

    /** Tong gia CAO NHAT uoc luong (cache = SUM(items.maxAmount) luc dang). */
    public long getTotalMaxAmount() {
        return totalMaxAmount;
    }

    /** Ghi chu chung cho ca batch, null neu khong nhap. */
    public String getNote() {
        return note;
    }

    /** Id tai khoan Tasker da dang batch nay. */
    public UUID getSubmittedByAccountId() {
        return submittedByAccountId;
    }

    /** Thoi diem dang, khong doi sau do. */
    public Instant getSubmittedAt() {
        return submittedAt;
    }

    /** Id tai khoan Poster da duyet/tu choi, null neu chua xu ly. */
    public UUID getReviewedByAccountId() {
        return reviewedByAccountId;
    }

    /** Thoi diem Poster duyet/tu choi, null neu chua xu ly. */
    public Instant getReviewedAt() {
        return reviewedAt;
    }

    /** Han Tasker phai xac nhan gia thuc te (= reviewedAt + 6h), null neu chua tung APPROVED. */
    public Instant getConfirmDeadlineAt() {
        return confirmDeadlineAt;
    }

    /** Thoi diem Tasker confirmPrice(), null neu chua confirm. */
    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    /** Thoi diem Tasker thu hoi, null neu chua tung thu hoi. */
    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    /** Ly do huy, bat buoc khi withdraw() luc dang APPROVED, co the null khi withdraw() luc PENDING hoac chua tung withdraw. */
    public ExtraCostWithdrawReason getWithdrawReasonCode() {
        return withdrawReasonCode;
    }

    /** Ghi chu ly do tu do, chi co gia tri khi withdrawReasonCode = OTHER. */
    public String getWithdrawReasonNote() {
        return withdrawReasonNote;
    }

    /** Thoi diem tao, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
