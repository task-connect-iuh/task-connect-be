package vn.taskconnect.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Dedupe cho viec xu ly su kien PaymentHeld/PaymentFailed cua module Task (task_processed_messages,
 * xem V74) - dung boi PaymentEscrowEventPollingJob (truoc 2026-10-15 la PaymentEscrowEventConsumer
 * dua tren RabbitMQ, da bo - xem Javadoc PaymentEscrowEventPollingJob). message_id = id dong
 * payment_outbox_messages (module Payment, doc qua PaymentFacade.pollUnpublishedEscrowEvents()).
 */
@Entity
@Table(name = "task_processed_messages")
public class TaskProcessedMessage {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "message_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID messageId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected TaskProcessedMessage() {
        // JPA
    }

    /** Ghi nhan 1 message_id da xu ly - goi TRUOC khi xu ly nghiep vu, trong CUNG transaction (xem PaymentEscrowEventConsumer). */
    public static TaskProcessedMessage of(UUID messageId, Instant processedAt) {
        TaskProcessedMessage entity = new TaskProcessedMessage();
        entity.messageId = messageId;
        entity.processedAt = processedAt;
        return entity;
    }
}
