package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Poster vua tu choi thu cong 1 ung vien (status chuyen REJECTED). Su kien Spring noi bo trong
 * cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Task publish (TaskApplicationService.reject()),
 * module Notification lang nghe de bao Tasker biet (UC17).
 */
public record TaskApplicationRejectedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
