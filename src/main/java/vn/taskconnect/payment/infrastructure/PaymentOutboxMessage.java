package vn.taskconnect.payment.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Mot dong outbox (payment_outbox_messages) - xem V71, .claude/rules/13-async-messaging.md.
 * Ghi CUNG transaction voi ban ghi nghiep vu lien quan (vd payment_escrow_holds chuyen HELD);
 * {@link PaymentOutboxRelayJob} (chay dinh ky, transaction rieng) doc cac dong chua publishedAt
 * va day len RabbitMQ.
 */
@Entity
@Table(name = "payment_outbox_messages")
public class PaymentOutboxMessage {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, length = 30, updatable = false)
    private String aggregateType;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "aggregate_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, length = 50, updatable = false)
    private String eventType;

    // KHONG dung @Lob - Hibernate anh xa String + @Lob sang CLOB, dialect MariaDB mong doi
    // TINYTEXT cho CLOB (lech voi TEXT khai bao o V71, SchemaManagementException luc khoi dong
    // that). columnDefinition tuong minh tranh han dialect tu suy doan sai.
    @Column(name = "payload", columnDefinition = "TEXT", nullable = false, updatable = false)
    private String payload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected PaymentOutboxMessage() {
        // JPA
    }

    /** Tao 1 dong outbox moi, chua publish (publishedAt null). */
    static PaymentOutboxMessage pending(UUID id, String aggregateType, UUID aggregateId, String eventType,
            String payload, Instant now) {
        PaymentOutboxMessage message = new PaymentOutboxMessage();
        message.id = id;
        message.aggregateType = aggregateType;
        message.aggregateId = aggregateId;
        message.eventType = eventType;
        message.payload = payload;
        message.createdAt = now;
        return message;
    }

    /** Danh dau da day len RabbitMQ thanh cong - goi boi PaymentOutboxRelayJob. */
    void markPublished(Instant now) {
        this.publishedAt = now;
    }

    UUID getId() {
        return id;
    }

    String getEventType() {
        return eventType;
    }

    String getPayload() {
        return payload;
    }

    Instant getPublishedAt() {
        return publishedAt;
    }
}
