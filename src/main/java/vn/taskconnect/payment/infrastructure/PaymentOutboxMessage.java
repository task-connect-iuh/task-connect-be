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
 * Ghi CUNG transaction voi ban ghi nghiep vu lien quan (vd payment_escrow_holds chuyen HELD).
 * Addendum (2026-10-15, bo RabbitMQ) - module Task tu doc cac dong chua publishedAt qua
 * PaymentFacade.pollUnpublishedEscrowEvents() (xem OutboxPublisher.pollUnpublished(),
 * PaymentEscrowEventPollingJob ben module Task) va xu ly truc tiep trong cung process, thay vi
 * day len broker nhu truoc.
 *
 * <p>Addendum (V84, cung ngay, bao cao nguoi dung: "bo RabbitMQ thi retry thanh vo han, khac ban
 * cu toi da 6 lan roi vao DLQ") - them attempt_count/last_error/failed_at de khoi phuc dung y
 * nghia "thu toi da N lan roi bo cuoc, dung spam" ma khong can broker - xem recordFailure()/
 * PaymentEscrowEventPollingJob.MAX_ATTEMPTS.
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

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "failed_at")
    private Instant failedAt;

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

    /** Danh dau da xu ly xong THANH CONG - goi boi PaymentEscrowEventPollingJob (qua PaymentFacade.markEscrowEventProcessed()). */
    void markPublished(Instant now) {
        this.publishedAt = now;
    }

    /**
     * Ghi nhan 1 lan thu xu ly that bai - tang attemptCount, luu lastError (cat gon 500 ky tu
     * khop do dai cot). Dat failedAt khi attemptCount dat toi maxAttempts - tu luc do
     * OutboxPublisher.pollUnpublished() khong con lay ra dong nay nua (dung spam retry vo han),
     * dung vai tro tuong duong Dead Letter Queue cu: nguoi kiem tra tu truy van truc tiep
     * {@code WHERE failed_at IS NOT NULL}, khong co hang doi rieng nao khac.
     */
    void recordFailure(String error, int maxAttempts, Instant now) {
        this.attemptCount++;
        this.lastError = error != null && error.length() > 500 ? error.substring(0, 500) : error;
        if (this.attemptCount >= maxAttempts) {
            this.failedAt = now;
        }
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

    int getAttemptCount() {
        return attemptCount;
    }

    String getLastError() {
        return lastError;
    }

    Instant getFailedAt() {
        return failedAt;
    }
}
