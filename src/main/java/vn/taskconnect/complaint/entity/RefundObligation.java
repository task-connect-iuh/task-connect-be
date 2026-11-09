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
import vn.taskconnect.complaint.api.RefundObligationStatus;

/**
 * Nghia vu Tasker tra lai tien cho Poster sau khi 1 Complaint duoc AGREED/RESOLVED voi so tien
 * hoan > 0 - mirror PlatformFeeObligation. Booking FULL_ESCROW: Tasker tra {@code taskerPaymentAmount}
 * (= R x 92%, lam tron XUONG), {@code platformContributionAmount} (= R - taskerPaymentAmount, phan
 * le + 8%) TaskConnect tu bu, KHONG thu Tasker - vi he thong da thuc su giu/giai ngan 92% do truoc
 * khi khieu nai mo ra. Booking FEE_ONLY_ESCROW (tien mat): Tasker tra DU 100% R, platformContributionAmount
 * = 0 - he thong chua tung giu dong nao cua khoan tien cong goc nen khong co gi de tu bu (quyet dinh
 * nguoi dung 2026-11-07, xem ComplaintFacadeImpl.createRefundObligation()). Ca 2 truong hop deu tra
 * qua PayOS 2 buoc (giong PaymentEscrowTopup: tao PENDING_PAYMENT truoc, attachCheckoutUrl() gan
 * sau). Webhook/markPaid() xac nhan Tasker da tra thi {@code PAID}; sau do
 * RefundPayoutJob chi ho TOAN BO R (khong phai chi taskerPaymentAmount) ve
 * {@code posterBankAccountId} qua payosPayoutId, chuyen {@code REFUNDED_TO_POSTER}. Qua dueAt ma
 * chua PAID thi RefundObligationExpiryJob chuyen OVERDUE - chan Tasker nhan viec moi
 * (PaymentFacade.hasOverdueRefundObligation()) cho den khi tra het, hoac den ky payoutReleasedEarnings()
 * ke tiep bi tru no (xem applyPartialPaymentFromPayout()).
 */
@Entity
@Table(name = "complaint_refund_obligations")
public class RefundObligation {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "complaint_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID complaintId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "booking_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID bookingId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "tasker_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID taskerId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "poster_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID posterId;

    @Column(name = "total_refund_amount", nullable = false, updatable = false)
    private long totalRefundAmount;

    @Column(name = "tasker_payment_amount", nullable = false, updatable = false)
    private long taskerPaymentAmount;

    @Column(name = "platform_contribution_amount", nullable = false, updatable = false)
    private long platformContributionAmount;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "poster_bank_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID posterBankAccountId;

    @Column(name = "payos_order_code", length = 100)
    private String payosOrderCode;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    @Column(name = "payos_payout_id", length = 100)
    private String payosPayoutId;

    @Column(name = "paid_amount", nullable = false)
    private long paidAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RefundObligationStatus status;

    @Column(name = "due_at", nullable = false, updatable = false)
    private Instant dueAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    protected RefundObligation() {
        // JPA
    }

    /** Tao 1 nghia vu hoan tien moi - luon PENDING_PAYMENT, paidAmount = 0. */
    public static RefundObligation pending(UUID id, UUID complaintId, UUID bookingId, UUID taskerId, UUID posterId,
            long totalRefundAmount, long taskerPaymentAmount, long platformContributionAmount,
            UUID posterBankAccountId, Instant dueAt, Instant now) {
        RefundObligation obligation = new RefundObligation();
        obligation.id = id;
        obligation.complaintId = complaintId;
        obligation.bookingId = bookingId;
        obligation.taskerId = taskerId;
        obligation.posterId = posterId;
        obligation.totalRefundAmount = totalRefundAmount;
        obligation.taskerPaymentAmount = taskerPaymentAmount;
        obligation.platformContributionAmount = platformContributionAmount;
        obligation.posterBankAccountId = posterBankAccountId;
        obligation.status = RefundObligationStatus.PENDING_PAYMENT;
        obligation.dueAt = dueAt;
        obligation.createdAt = now;
        return obligation;
    }

    /** Gan payosOrderCode/checkoutUrl sau khi PayOsClient.createPaymentLink() thanh cong - khong doi status. */
    public void attachCheckoutUrl(String payosOrderCode, String checkoutUrl) {
        this.payosOrderCode = payosOrderCode;
        this.checkoutUrl = checkoutUrl;
    }

    /**
     * Webhook/doi soat xac nhan Tasker da tra du qua PayOS - chap nhan tu PENDING_PAYMENT lan
     * OVERDUE. Nem IllegalStateException neu da PAID/REFUNDED_TO_POSTER roi.
     */
    public void markPaid(Instant now) {
        if (status == RefundObligationStatus.PAID || status == RefundObligationStatus.REFUNDED_TO_POSTER) {
            throw new IllegalStateException("Nghia vu hoan tien " + id + " da PAID roi.");
        }
        this.status = RefundObligationStatus.PAID;
        this.paidAmount = taskerPaymentAmount;
        this.paidAt = now;
    }

    /** Job quet dinh ky phat hien qua han - PENDING_PAYMENT -> OVERDUE. */
    public void markOverdue() {
        if (status != RefundObligationStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("Nghia vu hoan tien " + id + " khong o trang thai PENDING_PAYMENT.");
        }
        this.status = RefundObligationStatus.OVERDUE;
    }

    /** Gan payosPayoutId sau khi RefundPayoutJob chi ho PayOS thanh cong - khong doi status (cho markRefunded() rieng). */
    public void attachPayoutId(String payosPayoutId) {
        this.payosPayoutId = payosPayoutId;
    }

    /** Chi ho ve Poster thanh cong - PAID -> REFUNDED_TO_POSTER. Nem IllegalStateException neu chua PAID. */
    public void markRefunded(Instant now) {
        if (status != RefundObligationStatus.PAID) {
            throw new IllegalStateException("Nghia vu hoan tien " + id + " chua PAID, khong the chi ho.");
        }
        this.status = RefundObligationStatus.REFUNDED_TO_POSTER;
        this.refundedAt = now;
    }

    /**
     * Tru dan vao payout (quyet dinh nguoi dung: trừ tối đa theo số tiền payout hiện có) - dung
     * khi obligation dang OVERDUE va PaymentFacadeImpl.payoutReleasedEarnings() giu lai 1 phan/toan
     * bo payout cua Tasker de tra no nay THAY vi cho Tasker tu tra qua checkout link. amount phai
     * <= phan con thieu (taskerPaymentAmount - paidAmount), khong tu gioi han o day (caller tinh
     * truoc). Du het no (paidAmount == taskerPaymentAmount) thi tu chuyen PAID - job chi ho Poster
     * (RefundPayoutJob) van ap dung binh thuong tu day, chi khac nguon tien.
     */
    public void applyPartialPaymentFromPayout(long amount, Instant now) {
        if (status != RefundObligationStatus.OVERDUE && status != RefundObligationStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("Nghia vu hoan tien " + id + " khong con cho thanh toan.");
        }
        this.paidAmount += amount;
        if (this.paidAmount >= taskerPaymentAmount) {
            this.paidAmount = taskerPaymentAmount;
            this.status = RefundObligationStatus.PAID;
            this.paidAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getComplaintId() {
        return complaintId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getTaskerId() {
        return taskerId;
    }

    public UUID getPosterId() {
        return posterId;
    }

    public long getTotalRefundAmount() {
        return totalRefundAmount;
    }

    public long getTaskerPaymentAmount() {
        return taskerPaymentAmount;
    }

    public long getPlatformContributionAmount() {
        return platformContributionAmount;
    }

    public UUID getPosterBankAccountId() {
        return posterBankAccountId;
    }

    public String getPayosOrderCode() {
        return payosOrderCode;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public String getPayosPayoutId() {
        return payosPayoutId;
    }

    public long getPaidAmount() {
        return paidAmount;
    }

    public long getRemainingAmount() {
        return taskerPaymentAmount - paidAmount;
    }

    public RefundObligationStatus getStatus() {
        return status;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }
}
