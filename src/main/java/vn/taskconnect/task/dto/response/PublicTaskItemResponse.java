package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.task.api.SuppliesStatus;

/**
 * Mot cong viec dang OPEN hien cho KHACH chua dang nhap xem, dung cho GET /api/v1/public/tasks va
 * GET /api/v1/public/tasks/{taskId} (che do khach, 2026-11-12). DTO RIENG, khong dung lai
 * TaskFeedItemResponse: chi liet ke tuong minh cac truong an toan de cong khai (whitelist), nen them truong
 * moi vao Task/TaskFeedItemResponse sau nay khong tu dong lo ra ngoai.
 *
 * <p>CO CHU Y KHONG co (quyet dinh nguoi dung 2026-11-12: an vi tri hoan toan, an Poster): addressText, lat, lng,
 * locationType, arrivalNotes, distanceKm, suppliesNote, imageUrls, posterId, posterName, posterAvatarUrl.
 */
public record PublicTaskItemResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String title,
        String description,
        SuppliesStatus suppliesStatus,
        Long budgetAmount,
        Instant scheduledAt,
        Instant createdAt
) {
}
