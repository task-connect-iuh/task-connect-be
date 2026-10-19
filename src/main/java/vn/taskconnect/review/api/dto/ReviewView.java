package vn.taskconnect.review.api.dto;

import java.time.Instant;
import java.util.List;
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
        // Tag nhanh da chon luc gui (vd "Dung gio"), rong neu khong chon tag nao hoac danh gia
        // nay gui truoc khi co V65 (du lieu cu van gop trong "comment", khong hoi to).
        List<String> tags,
        ReviewVisibilityStatus visibilityStatus,
        Instant createdAt
) {
}
