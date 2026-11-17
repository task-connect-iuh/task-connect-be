package vn.taskconnect.complaint.entity;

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
import vn.taskconnect.complaint.api.ComplaintOutcome;
import vn.taskconnect.complaint.api.ComplaintReason;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.api.VerdictType;

/**
 * Khieu nai cua Poster ve 1 booking da COMPLETED (toi da 1 khieu nai/booking, UNIQUE(booking_id)).
 * {@code NEGOTIATING -> (AGREED | WITHDRAWN | ARBITRATION)}; {@code ARBITRATION -> (RESOLVED |
 * REJECTED | WITHDRAWN)}. Khong cho mo lai sau khi WITHDRAWN (xem ComplaintFacadeImpl.fileComplaint()
 * - kiem existsByBookingId, khong phan biet status).
 */
@Entity
@Table(name = "complaint_complaints")
public class Complaint {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "booking_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID bookingId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "poster_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID posterId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "tasker_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID taskerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 30, updatable = false)
    private ComplaintReason reason;

    @Column(name = "description", nullable = false, length = 2000, updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_outcome", nullable = false, length = 20, updatable = false)
    private ComplaintOutcome requestedOutcome;

    @Column(name = "requested_amount")
    private Long requestedAmount;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "refund_bank_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID refundBankAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ComplaintStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict_type", length = 20)
    private VerdictType verdictType;

    @Column(name = "verdict_refund_amount")
    private Long verdictRefundAmount;

    @Column(name = "verdict_reason", length = 2000)
    private String verdictReason;

    @Column(name = "verdict_sanction_days")
    private Integer verdictSanctionDays;

    @Column(name = "negotiation_expires_at", nullable = false)
    private Instant negotiationExpiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "agreed_at")
    private Instant agreedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "escalated_at")
    private Instant escalatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "is_reopened", nullable = false)
    private boolean isReopened;

    @Column(name = "reopened_at")
    private Instant reopenedAt;

    @Column(name = "rework_fail_reason", length = 500)
    private String reworkFailReason;

    @Column(name = "rework_items", length = 4000)
    private String reworkItems;

    protected Complaint() {
        // JPA
    }

    /** Mo 1 khieu nai moi - luon bat dau NEGOTIATING, negotiationExpiresAt = now + complaintNegotiationHours. */
    public static Complaint open(UUID id, UUID bookingId, UUID posterId, UUID taskerId, ComplaintReason reason,
            String description, ComplaintOutcome requestedOutcome, Long requestedAmount, UUID refundBankAccountId,
            Instant negotiationExpiresAt, Instant now) {
        Complaint complaint = new Complaint();
        complaint.id = id;
        complaint.bookingId = bookingId;
        complaint.posterId = posterId;
        complaint.taskerId = taskerId;
        complaint.reason = reason;
        complaint.description = description;
        complaint.requestedOutcome = requestedOutcome;
        complaint.requestedAmount = requestedAmount;
        complaint.refundBankAccountId = refundBankAccountId;
        complaint.status = ComplaintStatus.NEGOTIATING;
        complaint.negotiationExpiresAt = negotiationExpiresAt;
        complaint.createdAt = now;
        complaint.updatedAt = now;
        return complaint;
    }

    /** Poster/Tasker chap nhan 1 de xuat - NEGOTIATING -> AGREED. Nem IllegalStateException neu khong dang NEGOTIATING. */
    public void markAgreed(Instant now) {
        requireStatus(ComplaintStatus.NEGOTIATING);
        this.status = ComplaintStatus.AGREED;
        this.agreedAt = now;
        this.updatedAt = now;
    }

    /** Poster rut khieu nai - cho phep tu NEGOTIATING hoac ARBITRATION, khong cho resubmit sau do (xem Javadoc class). */
    public void withdraw(Instant now) {
        if (status != ComplaintStatus.NEGOTIATING && status != ComplaintStatus.ARBITRATION) {
            throw new IllegalStateException("Khieu nai " + id + " khong o trang thai cho phep rut.");
        }
        this.status = ComplaintStatus.WITHDRAWN;
        this.withdrawnAt = now;
        this.updatedAt = now;
    }

    /** Poster thay doi tai khoan ngan hang nhan hoan tien - chi cho phep khi con NEGOTIATING hoac ARBITRATION. */
    public void updateRefundBankAccount(UUID newBankAccountId, Instant now) {
        if (status != ComplaintStatus.NEGOTIATING && status != ComplaintStatus.ARBITRATION) {
            throw new IllegalStateException("Khieu nai " + id + " khong o trang thai cho phep doi tai khoan ngan hang.");
        }
        this.refundBankAccountId = newBankAccountId;
        this.updatedAt = now;
    }

    /** Het han thuong luong (job) hoac 1 ben chu dong "Moi Admin phan xu" - NEGOTIATING -> ARBITRATION. */
    public void escalateToArbitration(Instant now) {
        requireStatus(ComplaintStatus.NEGOTIATING);
        this.status = ComplaintStatus.ARBITRATION;
        this.escalatedAt = now;
        this.updatedAt = now;
    }

    /**
     * Admin ket luan - ARBITRATION -> (RESOLVED | REJECTED), luu lai toan bo chi tiet ket luan.
     * REQUIRE_REDO cung di toi RESOLVED (giong REFUND_POSTER) - chi REJECT_COMPLAINT moi di
     * REJECTED. reworkItems chi co y nghia khi verdictType == REQUIRE_REDO.
     */
    public void giveVerdict(VerdictType verdictType, Long verdictRefundAmount, String verdictReason,
            Integer verdictSanctionDays, String reworkItems, Instant now) {
        requireStatus(ComplaintStatus.ARBITRATION);
        this.verdictType = verdictType;
        this.verdictRefundAmount = verdictRefundAmount;
        this.verdictReason = verdictReason;
        this.verdictSanctionDays = verdictSanctionDays;
        this.status = verdictType == VerdictType.REJECT_COMPLAINT ? ComplaintStatus.REJECTED : ComplaintStatus.RESOLVED;
        if (verdictType == VerdictType.REQUIRE_REDO) {
            this.reworkItems = reworkItems;
        }
        this.resolvedAt = now;
        this.updatedAt = now;
    }

    /** Luu danh sach hang muc lam lai khi 2 ben tu thoa thuan (acceptProposal voi isRedoOffer). */
    public void setReworkItems(String reworkItems) {
        this.reworkItems = reworkItems;
    }

    /**
     * Mo lai CHINH complaint nay sang ARBITRATION vong 2 - dung khi Poster reject rework, hoac
     * Tasker khong nop gi truoc han ma requestedAmount == 0 (bat buoc qua Admin, quyet dinh nguoi
     * dung). Chi cho phep tu RESOLVED/AGREED VA chua tung reopen (toi da 1 lan/complaint). Nem
     * IllegalStateException neu pham 1 trong 2 dieu kien tren - gate "dep" (BusinessException) da
     * lam o ComplaintFacadeImpl truoc khi toi day.
     */
    public void reopen(String reworkFailReason, Instant now) {
        if (status != ComplaintStatus.RESOLVED && status != ComplaintStatus.AGREED) {
            throw new IllegalStateException("Khieu nai " + id + " khong o trang thai cho phep mo lai.");
        }
        if (isReopened) {
            throw new IllegalStateException("Khieu nai " + id + " da duoc mo lai 1 lan roi.");
        }
        this.status = ComplaintStatus.ARBITRATION;
        this.isReopened = true;
        this.reopenedAt = now;
        this.escalatedAt = now;
        this.reworkFailReason = reworkFailReason;
        this.updatedAt = now;
    }

    private void requireStatus(ComplaintStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Khieu nai " + id + " khong o trang thai " + expected + ".");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getPosterId() {
        return posterId;
    }

    public UUID getTaskerId() {
        return taskerId;
    }

    public ComplaintReason getReason() {
        return reason;
    }

    public String getDescription() {
        return description;
    }

    public ComplaintOutcome getRequestedOutcome() {
        return requestedOutcome;
    }

    public Long getRequestedAmount() {
        return requestedAmount;
    }

    public UUID getRefundBankAccountId() {
        return refundBankAccountId;
    }

    public ComplaintStatus getStatus() {
        return status;
    }

    public VerdictType getVerdictType() {
        return verdictType;
    }

    public Long getVerdictRefundAmount() {
        return verdictRefundAmount;
    }

    public String getVerdictReason() {
        return verdictReason;
    }

    public Integer getVerdictSanctionDays() {
        return verdictSanctionDays;
    }

    public Instant getNegotiationExpiresAt() {
        return negotiationExpiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getAgreedAt() {
        return agreedAt;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public Instant getEscalatedAt() {
        return escalatedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public boolean isReopened() {
        return isReopened;
    }

    public Instant getReopenedAt() {
        return reopenedAt;
    }

    public String getReworkFailReason() {
        return reworkFailReason;
    }

    public String getReworkItems() {
        return reworkItems;
    }
}
