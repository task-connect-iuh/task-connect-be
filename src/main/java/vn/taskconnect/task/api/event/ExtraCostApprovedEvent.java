package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot batch "Chi phi phat sinh" vua duoc Poster duyet. Su kien Spring noi bo trong cung tien
 * trinh, khong qua RabbitMQ (xem ADR-005) - Task publish (TaskExtraCostService.approve()),
 * module Notification lang nghe de bao Tasker da dang batch do biet (UC17).
 */
public record ExtraCostApprovedEvent(UUID applicationId, UUID taskId, UUID taskerId, long minAmount,
        long maxAmount) {
}
