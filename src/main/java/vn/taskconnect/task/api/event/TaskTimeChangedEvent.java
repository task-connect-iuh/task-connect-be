package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot don ung tuyen dang PENDING vua chuyen TIME_CHANGED_NEEDS_RECONFIRM vi Poster doi "Thoi
 * gian mong muon" cua task (UC07 Tier 3). Su kien Spring noi bo trong cung tien trinh, khong qua
 * RabbitMQ (xem ADR-005) - Task publish (TaskService.updateTask(), 1 su kien cho MOI don bi anh
 * huong), module Notification lang nghe de bao Tasker cua don do (UC17).
 */
public record TaskTimeChangedEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
