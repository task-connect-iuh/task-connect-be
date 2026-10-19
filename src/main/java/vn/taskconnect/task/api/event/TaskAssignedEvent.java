package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot Tasker vua duoc Poster chon cho mot cong viec (UC11). Su kien Spring noi bo trong cung
 * tien trinh, khong qua RabbitMQ (xem ADR-005) - Task publish (TaskApplicationService.confirm()),
 * module Notification lang nghe de bao Tasker biet (UC17).
 */
public record TaskAssignedEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
