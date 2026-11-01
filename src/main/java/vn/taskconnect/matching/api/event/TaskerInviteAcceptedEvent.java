package vn.taskconnect.matching.api.event;

import java.util.UUID;

/**
 * Tasker vua chap nhan mot loi moi truc tiep: task da ASSIGNED, booking da tao. Su kien Spring noi
 * bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Matching publish
 * (TaskerInviteService.accept()), module Notification lang nghe de bao Poster da moi biet (yeu cau
 * nguoi dung 2026-10-28). applicationId la don "vo chua" vua tao de gan kenh chat/booking.
 */
public record TaskerInviteAcceptedEvent(UUID inviteId, UUID taskId, UUID applicationId, UUID taskerId,
        UUID posterId) {
}
