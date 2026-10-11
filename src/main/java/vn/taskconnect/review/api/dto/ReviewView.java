package vn.taskconnect.review.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.review.api.ReviewVisibilityStatus;

/** Thong tin 1 danh gia, tra cho module khac qua ReviewFacade. */
public record ReviewView(
        UUID id,
        UUID applicationId,
        UUID reviewerId,
        UUID revieweeId,
        int score,
        String comment,
        ReviewVisibilityStatus visibilityStatus,
        Instant createdAt
) {
}
