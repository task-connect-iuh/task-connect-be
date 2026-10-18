package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Mot don con "song" vua tu dong chuyen REJECTED_AUTO vi Poster da chon mot ung vien khac cho
 * cong viec nay (UC11 "Chon nguoi nay"). Su kien Spring noi bo trong cung tien trinh, khong qua
 * RabbitMQ (xem ADR-005) - Task publish (TaskApplicationService.confirm(), 1 su kien cho MOI don
 * thua), module Notification lang nghe de bao tung Tasker thua biet (UC17).
 */
public record TaskApplicationRejectedAutoEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
