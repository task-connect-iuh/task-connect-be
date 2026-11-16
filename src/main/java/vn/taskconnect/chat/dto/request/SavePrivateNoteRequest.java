package vn.taskconnect.chat.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Du lieu luu ghi chu rieng, dung cho PUT /api/v1/chat/applications/{applicationId}/private-note
 * (2026-11-09). Chuoi rong (hoac chi khoang trang) nghia la xoa ghi chu.
 */
public record SavePrivateNoteRequest(
        @NotNull @Size(max = 2000) String content
) {
}
