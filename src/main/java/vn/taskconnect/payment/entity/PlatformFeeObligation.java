package vn.taskconnect.payment.entity;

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
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;

/**
 * Nghia vu Tasker tu nop phi nen tang cho 1 booking tra tien mat (PaymentMethod.FEE_ONLY_ESCROW,
 * quyet dinh nguoi dung 2026-10-15) - xem V83. Khac PaymentEscrowHold (Poster giu tien qua he
 * thong TRUOC khi lam): o day KHONG co tien nao duoc giu truoc, Poster/Tasker tu thanh toan 100%
 * truc tiep ngoai he thong, Tasker CHI no lai phi nen tang cho TaskConnect SAU KHI Poster xac nhan
 * hoan tat (xem BookingFacadeImpl.confirmCompletion()). 2 buoc PayOS giong PaymentEscrowTopup: tao
 * PENDING truoc (chua goi PayOS), attachCheckoutUrl() gan sau, webhook moi thuc su markPaid().
 * dueAt co dinh = luc tao + 3 ngay (xem PaymentFacadeImpl.PLATFORM_FEE_PAYMENT_DEADLINE) - qua
 * han ma chua PAID thi PlatformFeeObligationExpiryJob chuyen OVERDUE, chan Tasker ung tuyen viec
 * moi (TaskApplicationService.apply()) cho den khi tra xong (markPaid() van chap nhan tu OVERDUE).
 */
@Entity
@Table(name = "payment_platform_fee_obligations")
public class PlatformFeeObligation {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "booking_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID bookingId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "tasker_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID taskerId;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "amount", nullable = false, updatable = false)
    private long amount;

    @Column(name = "payos_order_code", length = 100)
    private String payosOrderCode;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PlatformFeeObligationStatus status;

    @Column(name = "due_at", nullable = false, updatable = false)
    private Instant dueAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    protected PlatformFeeObligation() {
        // JPA
    }

    /** Tao 1 nghia vu nop phi moi - luon PENDING, chua co payosOrderCode/checkoutUrl (gan sau qua attachCheckoutUrl()). */
    public static PlatformFeeObligation pending(UUID id, UUID bookingId, UUID taskerId, long amount, Instant dueAt,
            Instant now) {
        PlatformFeeObligation obligation = new PlatformFeeObligation();
        obligation.id = id;
        obligation.bookingId = bookingId;
        obligation.taskerId = taskerId;
        obligation.amount = amount;
        obligation.status = PlatformFeeObligationStatus.PENDING;
        obligation.dueAt = dueAt;
        obligation.createdAt = now;
        return obligation;
    }

    /** Gan payosOrderCode/checkoutUrl sau khi PayOsClient.createPaymentLink() tra ve thanh cong - khong doi status. */
    public void attachCheckoutUrl(String payosOrderCode, String checkoutUrl) {
        this.payosOrderCode = payosOrderCode;
        this.checkoutUrl = checkoutUrl;
    }

    /**
     * Webhook PayOS xac nhan da thanh toan - chap nhan tu PENDING LAN OVERDUE (Tasker tra tre van
     * duoc, chi la da bi chan ung tuyen viec moi trong luc cho). Nem IllegalStateException neu da
     * PAID roi (webhook gui lai lan 2).
     */
    public void markPaid(Instant now) {
        if (status == PlatformFeeObligationStatus.PAID) {
            throw new IllegalStateException("Nghia vu phi nen tang " + id + " da PAID roi.");
        }
        this.status = PlatformFeeObligationStatus.PAID;
        this.paidAt = now;
    }

    /** Job quet dinh ky (PlatformFeeObligationExpiryJob) phat hien qua han - PENDING -> OVERDUE. */
    public void markOverdue() {
        if (status != PlatformFeeObligationStatus.PENDING) {
            throw new IllegalStateException("Nghia vu phi nen tang " + id + " khong o trang thai PENDING.");
        }
        this.status = PlatformFeeObligationStatus.OVERDUE;
    }

    /** Id noi bo cua nghia vu nay. */
    public UUID getId() {
        return id;
    }

    /** Id booking tien mat lien quan (UNIQUE - 1 nghia vu cho moi booking). */
    public UUID getBookingId() {
        return bookingId;
    }

    /** Id Tasker phai tra khoan nay. */
    public UUID getTaskerId() {
        return taskerId;
    }

    /** So tien phi nen tang phai nop, don vi dong. */
    public long getAmount() {
        return amount;
    }

    /** Ma don hang PayOS, null neu chua goi PayOsClient. */
    public String getPayosOrderCode() {
        return payosOrderCode;
    }

    /** Link checkout PayOS cho Tasker thanh toan, null neu chua goi PayOsClient. */
    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    /** Trang thai hien tai. */
    public PlatformFeeObligationStatus getStatus() {
        return status;
    }

    /** Han chot phai thanh toan - co dinh luc tao + 3 ngay. */
    public Instant getDueAt() {
        return dueAt;
    }

    /** Thoi diem tao, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem webhook xac nhan PAID, null neu chua thanh toan. */
    public Instant getPaidAt() {
        return paidAt;
    }
}
