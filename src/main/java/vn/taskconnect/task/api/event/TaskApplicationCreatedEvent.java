package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot Tasker vua gui don ung tuyen cho mot cong viec. Su kien Spring noi bo trong cung tien
 * trinh, khong qua RabbitMQ (xem ADR-005) - Task publish (TaskApplicationService.apply()),
 * module Notification lang nghe de bao Poster biet vua co ung vien moi (UC17).
 */
public record TaskApplicationCreatedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
