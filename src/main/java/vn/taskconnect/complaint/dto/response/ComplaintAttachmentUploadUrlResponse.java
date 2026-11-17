package vn.taskconnect.complaint.dto.response;

import java.time.Instant;

/**
 * Ket qua xin presigned PUT URL cho 1 tep chung cu khieu nai - khong co publicUrl (object
 * rieng tu, giong mau ADR-004), client phai gui lai dung objectKey trong
 * SendComplaintMessageRequest.attachmentFileUrls sau khi PUT thanh cong.
 */
public record ComplaintAttachmentUploadUrlResponse(
        String uploadUrl,
        String objectKey,
        Instant expiresAt
) {
}
