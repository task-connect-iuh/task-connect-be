package vn.taskconnect.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Ghi chu rieng cua 1 tai khoan cho 1 hoi thoai (2026-11-09) - 1 dong/(applicationId, accountId),
 * chi chinh chu doc/ghi, doi phuong va Admin khong xem. Chi dung de doc; ghi (upsert) di qua cau
 * native ON DUPLICATE KEY UPDATE trong ChatPrivateNoteRepository de tranh insert trung khi FE tu
 * luu lien tuc.
 */
@Entity
@Table(name = "chat_private_notes")
public class ChatPrivateNote {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "application_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID applicationId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "content", nullable = false, length = 2000)
    private String content;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChatPrivateNote() {
        // JPA
    }

    /** Id noi bo cua dong ghi chu. */
    public UUID getId() {
        return id;
    }

    /** Id application (hoi thoai) ma ghi chu nay gan vao. */
    public UUID getApplicationId() {
        return applicationId;
    }

    /** Id tai khoan so huu ghi chu - nguoi duy nhat duoc doc/ghi. */
    public UUID getAccountId() {
        return accountId;
    }

    /** Noi dung ghi chu (khong bao gio rong - rong thi dong da bi xoa). */
    public String getContent() {
        return content;
    }

    /** Thoi diem luu gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
