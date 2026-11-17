package vn.taskconnect.notification.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Du lieu de nhac lich lam viec cho ca 2 ben vao toi hom truoc ngay hen (2026-11-04). scheduledAt la gio
 * Tasker CO MAT tai noi lam viec. addressText co the null (task khong con doc duoc) - noi dung tu bo phan
 * dia chi khi do.
 */
public record BookingScheduleReminderNotice(UUID posterId, UUID taskerId, UUID taskId, UUID applicationId,
        String taskTitle, String addressText, String taskerName, Instant scheduledAt) {
}
