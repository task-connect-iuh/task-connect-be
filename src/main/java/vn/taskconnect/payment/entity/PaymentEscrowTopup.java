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

/**
 * Mot phien thanh toan chi phi phat sinh qua PayOS cho 1 escrow hold (payment_escrow_topups) -
 * xem V68. Lop du lieu moi tao dot nay, CHUA noi vao PaymentFacade.topUpToTarget() (dot sau, can
 * PayOsClient - xem docs/PROGRESS-PAYMENT-MODULE.md). Khi wiring xong, held_amount cua
 * PaymentEscrowHold chi tang THAT khi webhook PayOS xac nhan ban ghi o day chuyen PAID, khong con
 * tang ngay luc tao nhu topUpToTarget() hien tai.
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

    protected PaymentEscrowTopup() {
        // JPA
    }

    /** Tao 1 phien thanh toan chi phi phat sinh moi - luon bat dau PENDING, chua co payosOrderCode/checkoutUrl (gan sau khi goi PayOsClient). */
    public static PaymentEscrowTopup pending(UUID id, UUID escrowHoldId, long deltaAmount, Instant now) {
        PaymentEscrowTopup topup = new PaymentEscrowTopup();
        topup.id = id;
        topup.escrowHoldId = escrowHoldId;
        topup.deltaAmount = deltaAmount;
        topup.status = EscrowTopupStatus.PENDING;
        topup.createdAt = now;
        return topup;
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
}
