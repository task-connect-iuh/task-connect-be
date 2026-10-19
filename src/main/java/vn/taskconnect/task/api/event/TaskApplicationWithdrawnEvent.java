package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot Tasker vua Rut ung tuyen hoac Khong quan tam nua cho mot don ung tuyen. Su kien Spring
 * noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Task publish
 * (TaskApplicationService.withdraw()), module Notification lang nghe de bao Poster biet (UC17).
 */
public record TaskApplicationWithdrawnEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
