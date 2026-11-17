package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Poster vua tu choi mot batch "Chi phi phat sinh". Su kien Spring noi bo trong cung tien trinh,
 * khong qua RabbitMQ (xem ADR-005) - Task publish (TaskExtraCostService.reject()), module
 * Notification lang nghe de bao Tasker da gui batch do biet (yeu cau nguoi dung 2026-10-28).
 */
public record ExtraCostRejectedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId, long amount) {
}
