package vn.taskconnect.complaint.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.common.storage.ImageContentTypes;
import vn.taskconnect.common.storage.S3PresignedUploadService;
import vn.taskconnect.common.storage.S3PresignedUploadService.PresignedUpload;
import vn.taskconnect.complaint.dto.request.ComplaintAttachmentUploadUrlRequest;
import vn.taskconnect.complaint.dto.response.ComplaintAttachmentUploadUrlResponse;
import vn.taskconnect.complaint.infrastructure.ComplaintAttachmentContentTypes;

/**
 * Sinh presigned URL de Poster/Tasker tu tai anh/video chung cu len S3 cho mot khieu nai,
 * prefix rieng tu "complaint-attachments/{complaintId}/" - cung mau voi
 * ChatAttachmentUploadService (object rieng tu, khong public-read, xem ADR-004). Them
 * 2026-11-01: phat hien FileComplaintRequest/SendComplaintMessageRequest khong co co che tu
 * sinh URL upload - man "Gui khieu nai" (man 02) can endpoint nay truoc khi goi
 * sendMessage() voi attachmentFileUrls.
 */
@Service
public class ComplaintAttachmentUploadService {

    /** URL upload chi co hieu luc ngan - du de client PUT ngay sau khi xin, khong de lo lau. */
    private static final Duration UPLOAD_URL_TTL = Duration.ofMinutes(5);

    private final S3PresignedUploadService s3Service;
    private final Clock clock;

    public ComplaintAttachmentUploadService(S3PresignedUploadService s3Service, Clock clock) {
        this.s3Service = s3Service;
        this.clock = clock;
    }

    /**
     * Kiem tra contentType nam trong whitelist tuong ung voi fileType
     * (ComplaintAttachmentContentTypes), sinh object key rieng cho khieu nai trong prefix
     * "complaint-attachments/{complaintId}/". Chi tra ve uploadUrl + objectKey (khong
     * publicUrl) - client phai gui lai objectKey nguyen ven trong
     * SendComplaintMessageRequest.attachmentFileUrls.
     */
    public ComplaintAttachmentUploadUrlResponse createUploadUrl(UUID complaintId,
            ComplaintAttachmentUploadUrlRequest request) {
        String contentType = ImageContentTypes.normalize(request.contentType());
        String extension = ComplaintAttachmentContentTypes.extensionFor(request.fileType(), contentType);
        if (extension == null) {
            throw new BusinessException(ErrorCode.CPL_UNSUPPORTED_ATTACHMENT_TYPE);
        }
        String objectKey = "complaint-attachments/%s/%s.%s".formatted(complaintId, UUID.randomUUID(), extension);
        PresignedUpload upload = s3Service.createPresignedPutUrl(objectKey, contentType, UPLOAD_URL_TTL);
        Instant expiresAt = clock.instant().plus(UPLOAD_URL_TTL);
        return new ComplaintAttachmentUploadUrlResponse(upload.uploadUrl(), objectKey, expiresAt);
    }
}
