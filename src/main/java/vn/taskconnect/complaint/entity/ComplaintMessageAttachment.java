package vn.taskconnect.complaint.entity;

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
import vn.taskconnect.complaint.api.AttachmentFileType;

/** Tep anh/video dinh kem 1 ComplaintMessage - toi da 8 tep/khieu nai (kiem o ComplaintFacadeImpl, khong ep o DB). */
@Entity
@Table(name = "complaint_message_attachments")
public class ComplaintMessageAttachment {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "complaint_message_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID complaintMessageId;

    @Column(name = "file_url", nullable = false, length = 500, updatable = false)
    private String fileUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_type", nullable = false, length = 20, updatable = false)
    private AttachmentFileType fileType;

    @Column(name = "file_size_bytes", nullable = false, updatable = false)
    private long fileSizeBytes;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    protected ComplaintMessageAttachment() {
        // JPA
    }

    public static ComplaintMessageAttachment of(UUID id, UUID complaintMessageId, String fileUrl,
            AttachmentFileType fileType, long fileSizeBytes, Instant now) {
        ComplaintMessageAttachment attachment = new ComplaintMessageAttachment();
        attachment.id = id;
        attachment.complaintMessageId = complaintMessageId;
        attachment.fileUrl = fileUrl;
        attachment.fileType = fileType;
        attachment.fileSizeBytes = fileSizeBytes;
        attachment.uploadedAt = now;
        return attachment;
    }

    public UUID getId() {
        return id;
    }

    public UUID getComplaintMessageId() {
        return complaintMessageId;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public AttachmentFileType getFileType() {
        return fileType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
