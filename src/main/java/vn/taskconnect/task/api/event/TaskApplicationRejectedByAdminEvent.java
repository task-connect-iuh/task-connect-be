package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot don con "song" (PENDING/INQUIRING/INVITED/TIME_CHANGED_NEEDS_RECONFIRM) bi anh huong khi
 * Admin tu choi ca cong viec dang hau kiem - task luc do con OPEN nen co the da co ung vien. Su
 * kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Task publish
 * (TaskService.rejectFlaggedTask(), 1 su kien cho MOI don con active), module Notification lang
 * nghe de bao tung Tasker biet (UC17).
 */
public record TaskApplicationRejectedByAdminEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
