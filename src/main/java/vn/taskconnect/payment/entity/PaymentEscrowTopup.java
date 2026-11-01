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
import vn.taskconnect.payment.api.EscrowTopupStatus;

/**
 * Mot phien thanh toan chi phi phat sinh qua PayOS cho 1 escrow hold (payment_escrow_topups) -
 * xem V68. Noi vao PaymentFacade.topUpToTarget()/requestTopupCheckoutLink() tu dot tich hop PayOS
 * thuc cho chi phi phat sinh (xem docs/PROGRESS-PAYMENT-MODULE.md) - cung 2 buoc voi
 * PaymentEscrowHold (tao PENDING truoc, goi PayOS gan checkoutUrl sau, webhook moi thuc su cong
 * delta_amount vao held_amount cua escrow hold tuong ung, xem PaymentWebhookService).
 */
@Entity
@Table(name = "payment_escrow_topups")
public class PaymentEscrowTopup {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "escrow_hold_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID escrowHoldId;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "delta_amount", nullable = false, updatable = false)
    private long deltaAmount;

    @Column(name = "payos_order_code", length = 100)
    private String payosOrderCode;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EscrowTopupStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected PaymentEscrowTopup() {
        // JPA
    }

    /** Tao 1 phien thanh toan chi phi phat sinh moi - luon bat dau PENDING, chua co payosOrderCode/checkoutUrl (gan sau khi goi PayOsClient). */
    public static PaymentEscrowTopup pending(UUID id, UUID escrowHoldId, long deltaAmount, Instant expiresAt,
            Instant now) {
        PaymentEscrowTopup topup = new PaymentEscrowTopup();
        topup.id = id;
        topup.escrowHoldId = escrowHoldId;
        topup.deltaAmount = deltaAmount;
        topup.status = EscrowTopupStatus.PENDING;
        topup.expiresAt = expiresAt;
        topup.createdAt = now;
        return topup;
    }

    /** Gan payosOrderCode/checkoutUrl sau khi PayOsClient.createPaymentLink() tra ve thanh cong - khong doi status (van PENDING). */
    public void attachCheckoutUrl(String payosOrderCode, String checkoutUrl) {
        this.payosOrderCode = payosOrderCode;
        this.checkoutUrl = checkoutUrl;
    }

    /**
     * Webhook PayOS xac nhan da thanh toan - PENDING -> PAID. Nem IllegalStateException neu
     * khong dang PENDING (webhook gui lai lan 2 - lop bao ve invariant cuoi cung, gate "dep" lam
     * o PaymentWebhookService truoc khi goi method nay qua dedupe payment_webhook_events).
     */
    public void markPaid(Instant now) {
        if (status != EscrowTopupStatus.PENDING) {
            throw new IllegalStateException("Escrow topup " + id + " khong o trang thai PENDING.");
        }
        this.status = EscrowTopupStatus.PAID;
        this.paidAt = now;
    }

    /**
     * Het han thanh toan (job quet dinh ky PaymentEscrowTopupExpiryJob, quyet dinh nguoi dung
     * 2026-10-14) - PENDING -> FAILED. Nem IllegalStateException neu khong dang PENDING.
     */
    public void markFailed(Instant now) {
        if (status != EscrowTopupStatus.PENDING) {
            throw new IllegalStateException("Escrow topup " + id + " khong o trang thai PENDING.");
        }
        this.status = EscrowTopupStatus.FAILED;
    }

    /** Id noi bo cua phien thanh toan nay. */
    public UUID getId() {
        return id;
    }

    /** Id escrow hold lien quan. */
    public UUID getEscrowHoldId() {
        return escrowHoldId;
    }

    /** Phan chenh lech can nap them, don vi dong. */
    public long getDeltaAmount() {
        return deltaAmount;
    }

    /** Ma don hang PayOS, null neu chua goi PayOsClient. */
    public String getPayosOrderCode() {
        return payosOrderCode;
    }

    /** Link checkout PayOS cho Poster thanh toan, null neu chua goi PayOsClient. */
    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    /** Trang thai hien tai. */
    public EscrowTopupStatus getStatus() {
        return status;
    }

    /** Thoi diem tao, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem webhook xac nhan PAID, null neu chua thanh toan. */
    public Instant getPaidAt() {
        return paidAt;
    }

    /** Han thanh toan, null cho du lieu tao truoc 2026-10-14 (chua co khai niem het han). */
    public Instant getExpiresAt() {
        return expiresAt;
    }
}
