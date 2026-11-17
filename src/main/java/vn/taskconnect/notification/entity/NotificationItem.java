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
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.NotificationType;

/**
 * Mot dong trong trung tam thong bao (notification_items, UC17, V66) - luon tao san voi
 * title/body da dung tieng Viet TAI THOI DIEM GHI (khong render lai luc doc, xem Javadoc
 * NotificationFacadeImpl), khac han OTP/email cua module nay vi day la ban ghi doc lai nhieu
 * lan qua GET /api/v1/notifications. Mot dong chua doc co the bi GOP them su kien cung loai/cung
 * viec (xem NotificationFacadeImpl.recordGrouped/recordReplacing, V99): khi do title/body/
 * applicationId/chatMessageId/groupCount duoc ghi de bang UPDATE nguyen tu o repository va
 * createdAt la moc hoat dong gan nhat (de dong noi len dau danh sach). Dong da doc khong bao
 * gio bi gop nua.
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

    // Vai tro cua nguoi nhan trong giao dich (V100) - null khi khong tra cuu duoc luc ghi, xem RecipientRoleResolver.
    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_role", length = 10, updatable = false)
    private NotificationRecipientRole recipientRole;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "body", nullable = false)
    private String body;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "task_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID taskId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)")
    private UUID applicationId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "chat_message_id", columnDefinition = "BINARY(16)")
    private UUID chatMessageId;

    // Khieu nai lien quan (them 2026-11-17, UC "thong bao khieu nai") - khac han taskId/applicationId
    // vi Complaint khong gan truc tiep voi 1 task/don nao ma Poster/Tasker da biet qua taskId - FE dung
    // truong nay de dieu huong thang toi /khieu-nai/{complaintId} khi bam vao thong bao loai COMPLAINT_*.
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "complaint_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID complaintId;

    @Column(name = "is_money_related", nullable = false, updatable = false)
    private boolean moneyRelated;

    @Column(name = "group_count", nullable = false)
    private int groupCount = 1;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected NotificationItem() {
        // JPA
    }

    /**
     * Tao 1 thong bao moi, luon bat dau chua doc (readAt = null). taskId/applicationId co the
     * null tuy loai (xem Javadoc NotificationType). chatMessageId chi khac null cho 3 loai
     * PRICE_PROPOSAL_* - de FE cuon thang toi dung card trong khung chat. recipientRole co the null
     * (xem Javadoc truong recipientRole).
     */
    public static NotificationItem create(UUID id, UUID recipientAccountId, NotificationType type,
            NotificationRecipientRole recipientRole, String title, String body, UUID taskId, UUID applicationId,
            UUID chatMessageId, boolean moneyRelated, Instant now) {
        return create(id, recipientAccountId, type, recipientRole, title, body, taskId, applicationId, chatMessageId,
                null, moneyRelated, now);
    }

    /** Qua tai them complaintId (cac loai COMPLAINT_*) - xem Javadoc truong complaintId. */
    public static NotificationItem create(UUID id, UUID recipientAccountId, NotificationType type,
            NotificationRecipientRole recipientRole, String title, String body, UUID taskId, UUID applicationId,
            UUID chatMessageId, UUID complaintId, boolean moneyRelated, Instant now) {
        NotificationItem item = new NotificationItem();
        item.id = id;
        item.recipientAccountId = recipientAccountId;
        item.type = type;
        item.recipientRole = recipientRole;
        item.title = title;
        item.body = body;
        item.taskId = taskId;
        item.applicationId = applicationId;
        item.chatMessageId = chatMessageId;
        item.complaintId = complaintId;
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

    /** Vai tro cua nguoi nhan trong giao dich (Poster/Tasker), null neu khong xac dinh duoc luc ghi. */
    public NotificationRecipientRole getRecipientRole() {
        return recipientRole;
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

    /** Khieu nai lien quan, null cho cac loai thong bao khong phai COMPLAINT_* (xem Javadoc truong complaintId). */
    public UUID getComplaintId() {
        return complaintId;
    }

    /** Co to vang o FE khong (rule 20-design-system.md, chi danh cho tien). */
    public boolean isMoneyRelated() {
        return moneyRelated;
    }

    /** So su kien da gop vao dong nay (1 = chua gop). */
    public int getGroupCount() {
        return groupCount;
    }

    /** Thoi diem doc lan dau, null neu chua doc. */
    public Instant getReadAt() {
        return readAt;
    }

    /** Thoi diem thong bao nay duoc tao, hoac thoi diem gop su kien gan nhat vao no. */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
