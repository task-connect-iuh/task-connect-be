package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Mot viec Tasker da duoc chon (da thanh toan, chua xong) co gio hen trung voi viec Tasker dang xem
 * - FE dung de hien dialog canh bao mem truoc khi ung tuyen (2026-11-05). taskTitle lay tu Task
 * (Booking khong biet ten viec), scheduledAt la gio hen hien tai cua viec da nhan.
 */
public record ScheduleConflictResponse(
        UUID taskId,
        String taskTitle,
        Instant scheduledAt
) {
}
