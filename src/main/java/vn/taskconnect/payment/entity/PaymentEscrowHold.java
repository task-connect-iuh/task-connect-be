package vn.taskconnect.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.payment.api.EscrowHoldStatus;

/**
 * Mot ban ghi tam giu tien that cho 1 booking (payment_escrow_holds) - xem V50. posterId/taskerId
 * la SAO CHEP (denormalize) tu Booking luc tao (Payment khong goi dong bo nguoc ve Booking, xem
 * Javadoc PaymentFacade). status HELD luc moi tao, chuyen RELEASED qua markReleased() (2026-10-07,
 * xem Javadoc EscrowHoldStatus).
 *
 * <p>Addendum (quyet dinh nguoi dung) - tich hop PayOS thuc: vong doi thuc te gio la
 * {@code PENDING -> HELD -> RELEASED|REFUNDED}, {@code PENDING -> FAILED}. {@link #pendingPayment}
 * la factory MOI (thay the {@link #open}) - bat dau PENDING, chua giu tien that, cho Poster thanh
 * toan qua PayOS trong vong {@code expiresAt}. {@link #open} GIU LAI nguyen trang (tao thang
 * HELD) chi de cac test cu/moi dung lam fixture nhanh cho release()/refund() - khong con duoc
 * goi tu PaymentFacadeImpl nua.
 */
@Entity
@Table(name = "payment_escrow_holds")
public class PaymentEscrowHold {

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

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "held_amount", nullable = false)
    private long heldAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EscrowHoldStatus status;

    @Column(name = "payos_order_code", length = 100)
    private String payosOrderCode;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    @Column(name = "payer_bank_bin", length = 20)
    private String payerBankBin;

    @Column(name = "payer_account_number_enc")
    private byte[] payerAccountNumberEnc;

    @Column(name = "payer_account_name", length = 150)
    private String payerAccountName;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "refund_payos_payout_id", length = 100)
    private String refundPayosPayoutId;

    @Column(name = "refund_idempotency_key", length = 36)
    private String refundIdempotencyKey;

    @Column(name = "refund_completed_at")
    private Instant refundCompletedAt;

    @Column(name = "refund_failure_reason", length = 255)
    private String refundFailureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Khoa lac quan (optimistic lock) - BAT BUOC vi hang nay co THE bi ghi dong thoi tu 2 nguon
     * doc lap: webhook PayOS (PaymentWebhookService) va job quet het han
     * (PaymentEscrowExpiryJob). Khong co version, UPDATE "blind" cua JPA co the GHI DE mat du
     * lieu that su (vd job het han doc duoc PENDING truoc khi webhook commit HELD, roi ghi de
     * FAILED len tren HELD da thanh cong - mat tien that). Hibernate tu dong them "AND version = ?"
     * vao UPDATE va nem OptimisticLockingFailureException neu khong con khop - ca 2 noi goi phai
     * bat loi nay va BO QUA (coi nhu giao dich da duoc ben kia xu ly dung), khong duoc nem tiep.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PaymentEscrowHold() {
        // JPA
    }

    /**
     * Mo 1 ban ghi tam giu moi, cho Poster thanh toan qua PayOS (PENDING) - dung boi
     * PaymentFacadeImpl.holdInitial() tu dot tich hop PayOS thuc. payosOrderCode/checkoutUrl gan
     * sau (qua {@link #attachCheckoutUrl}) vi phai goi PayOsClient NGOAI transaction dang luu ban
     * ghi nay (.claude/rules/14-payment-escrow.md "cam goi API ben ngoai trong transaction dang
     * mo").
     */
    public static PaymentEscrowHold pendingPayment(UUID id, UUID bookingId, UUID posterId, UUID taskerId,
            long heldAmount, Instant expiresAt, Instant now) {
        PaymentEscrowHold hold = new PaymentEscrowHold();
        hold.id = id;
        hold.bookingId = bookingId;
        hold.posterId = posterId;
        hold.taskerId = taskerId;
        hold.heldAmount = heldAmount;
        hold.status = EscrowHoldStatus.PENDING;
        hold.expiresAt = expiresAt;
        hold.createdAt = now;
        hold.updatedAt = now;
        return hold;
    }

    /** Mo 1 ban ghi tam giu moi - luon bat dau HELD ngay, dung lam fixture nhanh cho test release()/refund(). */
    public static PaymentEscrowHold open(UUID id, UUID bookingId, UUID posterId, UUID taskerId, long heldAmount,
            Instant now) {
        PaymentEscrowHold hold = new PaymentEscrowHold();
        hold.id = id;
        hold.bookingId = bookingId;
        hold.posterId = posterId;
        hold.taskerId = taskerId;
        hold.heldAmount = heldAmount;
        hold.status = EscrowHoldStatus.HELD;
        hold.createdAt = now;
        hold.updatedAt = now;
        return hold;
    }

    /** Gan payosOrderCode/checkoutUrl sau khi PayOsClient.createPaymentLink() tra ve thanh cong - khong doi status (van PENDING). */
    public void attachCheckoutUrl(String payosOrderCode, String checkoutUrl, Instant now) {
        this.payosOrderCode = payosOrderCode;
        this.checkoutUrl = checkoutUrl;
        this.updatedAt = now;
    }

    /**
     * Webhook PayOS xac nhan da thanh toan - PENDING -> HELD. Luu lai thong tin tai khoan nguon
     * (payer_*) tu du lieu webhook de PaymentFacade.refund() tra tien thang ve dung nguoi, khong
     * can Poster tu lien ket lai. Nem IllegalStateException neu khong dang PENDING (webhook gui
     * lai lan 2 - lop bao ve invariant cuoi cung, gate "dep" lam o PaymentWebhookService truoc
     * khi goi method nay qua dedupe payment_webhook_events).
     */
    public void markHeld(String payerBankBin, byte[] payerAccountNumberEnc, String payerAccountName, Instant now) {
        if (status != EscrowHoldStatus.PENDING) {
            throw new IllegalStateException("Escrow hold " + id + " khong o trang thai PENDING.");
        }
        this.status = EscrowHoldStatus.HELD;
        this.payerBankBin = payerBankBin;
        this.payerAccountNumberEnc = payerAccountNumberEnc;
        this.payerAccountName = payerAccountName;
        this.updatedAt = now;
    }

    /** Het han thanh toan (job quet dinh ky) - PENDING -> FAILED. Nem IllegalStateException neu khong dang PENDING. */
    public void markFailed(Instant now) {
        if (status != EscrowHoldStatus.PENDING) {
            throw new IllegalStateException("Escrow hold " + id + " khong o trang thai PENDING.");
        }
        this.status = EscrowHoldStatus.FAILED;
        this.updatedAt = now;
    }

    /** Tang so tien dang tam giu - dung khi Poster nap them sau khi 1 chi phi phat sinh duoc duyet (topUpToTarget). */
    public void increaseHeldAmount(long delta, Instant now) {
        this.heldAmount += delta;
        this.updatedAt = now;
    }

    /**
     * Giai ngan (2026-10-07) - HELD -> RELEASED. Nem IllegalStateException neu khong dang HELD
     * (goi lai lan 2 cho cung booking) - lop bao ve invariant cuoi cung, gate nghiep vu "dep" da
     * lam o PaymentFacadeImpl truoc khi goi method nay.
     */
    public void markReleased(Instant now) {
        if (status != EscrowHoldStatus.HELD) {
            throw new IllegalStateException("Escrow hold " + id + " khong o trang thai HELD.");
        }
        this.status = EscrowHoldStatus.RELEASED;
        this.updatedAt = now;
    }

    /**
     * Hoan tien (moi) - HELD -> REFUNDED, dung khi huy 1 booking con dang CONFIRMED (truoc khi
     * Tasker bam "Bat dau di chuyen"). Nem IllegalStateException neu khong dang HELD, cung pattern
     * voi markReleased() - gate nghiep vu "dep" (ESCROW_NOT_HELD) da lam o PaymentFacadeImpl truoc
     * khi goi method nay.
     */
    public void markRefunded(Instant now) {
        if (status != EscrowHoldStatus.HELD) {
            throw new IllegalStateException("Escrow hold " + id + " khong o trang thai HELD.");
        }
        this.status = EscrowHoldStatus.REFUNDED;
        // Khoa co dinh suot doi ban ghi (xem V145) - gan tai day, KHONG gan luc goi PayOS, de
        // EscrowRefundPayoutJob thu lai bao nhieu lan cung mang dung mot khoa.
        this.refundIdempotencyKey = this.id.toString();
        this.updatedAt = now;
    }

    /**
     * Gan payosPayoutId sau khi EscrowRefundPayoutJob chi ho PayOS thanh cong ve dung tai khoan
     * payer_* da capture luc markHeld() - khong doi status (da REFUNDED tu truoc do, xem
     * markRefunded()). Mirror RefundObligation.attachPayoutId().
     */
    public void attachRefundPayoutId(String payosPayoutId, Instant now) {
        this.refundPayosPayoutId = payosPayoutId;
        this.updatedAt = now;
    }

    /**
     * EscrowRefundPayoutJob doi chieu (reconcile) qua PayOsClient.getPayout() thay bao PayOS da
     * chi tien xong (approvalState=COMPLETED) - mirror PaymentWithdrawRequest.markCompleted().
     */
    public void markRefundCompleted(Instant now) {
        this.refundCompletedAt = now;
        this.updatedAt = now;
    }

    /**
     * EscrowRefundPayoutJob doi chieu thay PayOS tu choi/huy payout (REJECTED/CANCELLED/FAILED/
     * PARTIAL_COMPLETED) - khong tu dong retry (khong co wallet balance de dao nguoc nhu
     * payment_withdraw_requests), chi ghi nhan de ops/admin biet ma can tay. Mirror
     * PaymentWithdrawRequest.markFailed() ve hinh dang, khac ve hau qua.
     */
    public void markRefundFailed(String reason, Instant now) {
        this.refundFailureReason = reason;
        this.updatedAt = now;
    }

    /** Id noi bo cua ban ghi tam giu nay. */
    public UUID getId() {
        return id;
    }

    /** Id booking lien quan - UNIQUE, moi booking toi da 1 ban ghi. */
    public UUID getBookingId() {
        return bookingId;
    }

    /** Id tai khoan Poster - nguoi tien duoc giu tu vi. */
    public UUID getPosterId() {
        return posterId;
    }

    /** Id tai khoan Tasker - nguoi se nhan tien khi giai ngan (ngoai pham vi dot nay). */
    public UUID getTaskerId() {
        return taskerId;
    }

    /** Tong dang tam giu (hoac muc tieu can giu neu con PENDING), don vi dong. */
    public long getHeldAmount() {
        return heldAmount;
    }

    /** Trang thai hien tai - xem Javadoc EscrowHoldStatus. */
    public EscrowHoldStatus getStatus() {
        return status;
    }

    /** Ma don hang PayOS, null neu chua tung goi PayOsClient (chi xay ra giua luc tao va attachCheckoutUrl()). */
    public String getPayosOrderCode() {
        return payosOrderCode;
    }

    /** Link checkout PayOS cho Poster thanh toan, null cung dieu kien voi payosOrderCode. */
    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    /** Ma BIN ngan hang Poster da dung de thanh toan, null neu con PENDING/chua tung HELD. */
    public String getPayerBankBin() {
        return payerBankBin;
    }

    /** Blob so tai khoan nguon da ma hoa AES-256-GCM, null cung dieu kien voi payerBankBin. */
    public byte[] getPayerAccountNumberEnc() {
        return payerAccountNumberEnc;
    }

    /** Ten chu tai khoan nguon PayOS tra ve, null cung dieu kien voi payerBankBin. */
    public String getPayerAccountName() {
        return payerAccountName;
    }

    /** Han chot Poster phai thanh toan xong, null neu hold nay khong tao qua luong PENDING (fixture test open()). */
    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** Ma payout PayOS da chi ho tien hoan ve payer_* thanh cong, null neu REFUNDED nhung chua payout xong (cho EscrowRefundPayoutJob retry). */
    public String getRefundPayosPayoutId() {
        return refundPayosPayoutId;
    }

    /** Khoa x-idempotency-key co dinh gui PayOS khi chi ho hoan tien, null neu chua tung REFUNDED. */
    public String getRefundIdempotencyKey() {
        return refundIdempotencyKey;
    }

    /** Thoi diem EscrowRefundPayoutJob xac nhan PayOS da chi tien hoan xong, null neu chua doi chieu xong. */
    public Instant getRefundCompletedAt() {
        return refundCompletedAt;
    }

    /** Ly do PayOS tu choi/huy payout hoan tien (neu co) - khong tu dong retry, chi de ops/admin biet. */
    public String getRefundFailureReason() {
        return refundFailureReason;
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
