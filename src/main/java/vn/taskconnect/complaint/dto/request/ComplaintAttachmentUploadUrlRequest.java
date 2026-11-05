package vn.taskconnect.complaint.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import vn.taskconnect.complaint.api.AttachmentFileType;

/**
 * Du lieu xin 1 presigned PUT URL de tu tai len 1 tep chung cu (anh/video) cho khieu nai,
 * dung cho POST /api/v1/complaints/{id}/attachments/upload-url. fileType phai la IMAGE/VIDEO
 * (400 neu truyen loai khac hoac contentType khong nam trong whitelist tuong ung - xem
 * ComplaintAttachmentUploadService).
 */
public record ComplaintAttachmentUploadUrlRequest(
        @NotBlank String contentType,
        @NotNull AttachmentFileType fileType
) {
}
