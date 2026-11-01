package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Tasker vua gui mot batch "Chi phi phat sinh" cho Poster duyet. Su kien Spring noi bo trong cung
 * tien trinh, khong qua RabbitMQ (xem ADR-005) - Task publish (TaskExtraCostService.submit()),
 * module Notification lang nghe de bao Poster chu task biet (yeu cau nguoi dung 2026-10-28).
 */
public record ExtraCostSubmittedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId, long amount) {
}
