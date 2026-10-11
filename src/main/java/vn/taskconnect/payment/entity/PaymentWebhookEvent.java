package vn.taskconnect.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Mot ban ghi dedupe webhook cong thanh toan (payment_webhook_events) - xem V69. Insert 1 dong o
 * day TRUOC khi xu ly nghiep vu; trung UNIQUE(provider, order_code, payload_hash) thi bo qua im
 * lang, khong nem loi (callback co the gui lai nhieu lan, xem .claude/rules/14-payment-escrow.md).
 * Lop du lieu moi tao dot nay, CHUA co controller webhook nao insert vao (dot sau, can
 * PayOsClient - xem docs/PROGRESS-PAYMENT-MODULE.md).
 */
@Entity
@Table(name = "payment_webhook_events")
public class PaymentWebhookEvent {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "provider", nullable = false, length = 20, updatable = false)
    private String provider;

    @Column(name = "order_code", nullable = false, length = 100, updatable = false)
    private String orderCode;

    @Column(name = "payload_hash", nullable = false, length = 64, updatable = false)
    private String payloadHash;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    protected PaymentWebhookEvent() {
        // JPA
    }

    /** Ghi nhan 1 webhook PayOS da nhan - goi truoc khi xu ly nghiep vu, UNIQUE constraint tu chan trung lap. */
    public static PaymentWebhookEvent payos(UUID id, String orderCode, String payloadHash, Instant now) {
        PaymentWebhookEvent event = new PaymentWebhookEvent();
        event.id = id;
        event.provider = "PAYOS";
        event.orderCode = orderCode;
        event.payloadHash = payloadHash;
        event.receivedAt = now;
        return event;
    }

    /** Id noi bo cua ban ghi nay. */
    public UUID getId() {
        return id;
    }

    /** Ten cong thanh toan - luon "PAYOS" dot nay. */
    public String getProvider() {
        return provider;
    }

    /** Ma don hang PayOS lien quan. */
    public String getOrderCode() {
        return orderCode;
    }

    /** Hash SHA-256 cua payload tho, dung phat hien webhook gui lai cung noi dung. */
    public String getPayloadHash() {
        return payloadHash;
    }

    /** Thoi diem nhan webhook. */
    public Instant getReceivedAt() {
        return receivedAt;
    }
}
