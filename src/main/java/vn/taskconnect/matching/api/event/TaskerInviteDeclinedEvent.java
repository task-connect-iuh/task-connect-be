package vn.taskconnect.matching.api.event;

import java.util.UUID;

/**
 * Tasker vua tu choi mot loi moi truc tiep. Su kien Spring noi bo trong cung tien trinh, khong qua
 * RabbitMQ (xem ADR-005) - Matching publish (TaskerInviteService.decline()), module Notification
 * lang nghe de bao Poster da moi biet (yeu cau nguoi dung 2026-10-28).
 */
public record TaskerInviteDeclinedEvent(UUID inviteId, UUID taskId, UUID taskerId, UUID posterId) {
}
