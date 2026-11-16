package vn.taskconnect.chat.dto.response;

import java.time.Instant;

/**
 * Ghi chu rieng cua nguoi dang goi cho 1 hoi thoai (2026-11-09) - content rong va updatedAt null khi
 * chua tung ghi chu (hoac vua xoa het).
 */
public record ChatPrivateNoteResponse(
        String content,
        Instant updatedAt
) {
}
