package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Admin vua tu choi mot cong viec dang hau kiem (status chuyen REJECTED). Su kien Spring noi bo
 * trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Task publish
 * (TaskService.rejectFlaggedTask()), module Notification lang nghe de bao Poster chu task biet (UC17).
 */
public record TaskRejectedByAdminEvent(UUID taskId, UUID posterId) {
}
