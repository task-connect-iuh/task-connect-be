package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot don TIME_CHANGED_NEEDS_RECONFIRM vua duoc chinh Tasker xac nhan lai ("Van nhan viec", UC07
 * Tier 3). Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Task
 * publish (TaskApplicationService.reconfirmAfterTimeChange()), module Notification lang nghe de
 * bao Poster (nguoi da doi gio ban dau) biet Tasker van giu lich (UC17) - doi xung voi
 * TaskTimeChangedEvent (chieu Poster -> Tasker).
 */
public record TaskTimeReconfirmedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
