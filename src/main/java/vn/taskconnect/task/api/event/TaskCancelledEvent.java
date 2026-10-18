package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot don ung tuyen con "song" vua bi huy theo vi Poster huy ca cong viec (UC07, truoc khi
 * ASSIGNED). Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) -
 * Task publish (TaskService.cancelTask(), 1 su kien cho MOI don bi huy), module Notification
 * lang nghe de bao tung Tasker bi anh huong (UC17).
 */
public record TaskCancelledEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
