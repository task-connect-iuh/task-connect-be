package vn.taskconnect.notification.entity;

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
import vn.taskconnect.notification.api.NotificationType;

/**
 * Mot dong trong trung tam thong bao (notification_items, UC17, V66) - luon tao san voi
 * title/body da dung tieng Viet TAI THOI DIEM GHI (khong render lai luc doc, xem Javadoc
 * NotificationFacadeImpl), khac han OTP/email cua module nay vi day la ban ghi doc lai nhieu
 * lan qua GET /api/v1/notifications. Khong co truong "edited" - mot khi tao xong chi doi duoc
 * readAt.
 */
@Entity
@Table(name = "notification_items")
public class NotificationItem {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "recipient_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID recipientAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40, updatable = false)
    private NotificationType type;

    @Column(name = "title", nullable = false, updatable = false)
    private String title;

    @Column(name = "body", nullable = false, updatable = false)
    private String body;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "task_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID taskId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID applicationId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "chat_message_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID chatMessageId;

    @Column(name = "is_money_related", nullable = false, updatable = false)
    private boolean moneyRelated;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected NotificationItem() {
        // JPA
    }

    /**
     * Tao 1 thong bao moi, luon bat dau chua doc (readAt = null). taskId/applicationId co the
     * null tuy loai (xem Javadoc NotificationType). chatMessageId chi khac null cho 3 loai
     * PRICE_PROPOSAL_* - de FE cuon thang toi dung card trong khung chat.
     */
    public static NotificationItem create(UUID id, UUID recipientAccountId, NotificationType type, String title,
            String body, UUID taskId, UUID applicationId, UUID chatMessageId, boolean moneyRelated, Instant now) {
        NotificationItem item = new NotificationItem();
        item.id = id;
        item.recipientAccountId = recipientAccountId;
        item.type = type;
        item.title = title;
        item.body = body;
        item.taskId = taskId;
        item.applicationId = applicationId;
        item.chatMessageId = chatMessageId;
        item.moneyRelated = moneyRelated;
        item.createdAt = now;
        return item;
    }

    /** Danh dau da doc - idempotent, khong ghi de readAt neu da doc tu truoc (giu moc thoi gian doc DAU TIEN). */
    public void markRead(Instant now) {
        if (this.readAt == null) {
            this.readAt = now;
        }
    }

    /** Id noi bo cua thong bao nay. */
    public UUID getId() {
        return id;
    }

    /** Ai nhan thong bao nay. */
    public UUID getRecipientAccountId() {
        return recipientAccountId;
    }

    /** Loai thong bao - FE dung de chon icon. */
    public NotificationType getType() {
        return type;
    }

    /** Tieu de da dung san bang tieng Viet. */
    public String getTitle() {
        return title;
    }

    /** Noi dung da dung san bang tieng Viet. */
    public String getBody() {
        return body;
    }

    /** Task lien quan, null neu loai thong bao nay khong gan voi 1 task cu the. */
    public UUID getTaskId() {
        return taskId;
    }

    /** Application lien quan, null neu loai thong bao nay khong gan voi 1 don cu the. */
    public UUID getApplicationId() {
        return applicationId;
    }

    /** Tin nhan PRICE_PROPOSAL lien quan, null cho cac loai thong bao khac (xem Javadoc create()). */
    public UUID getChatMessageId() {
        return chatMessageId;
    }

    /** Co to vang o FE khong (rule 20-design-system.md, chi danh cho tien). */
    public boolean isMoneyRelated() {
        return moneyRelated;
    }

    /** Thoi diem doc lan dau, null neu chua doc. */
    public Instant getReadAt() {
        return readAt;
    }

    /** Thoi diem thong bao nay duoc tao. */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
