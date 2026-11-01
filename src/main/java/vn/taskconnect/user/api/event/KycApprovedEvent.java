package vn.taskconnect.user.api.event;

import java.util.UUID;

/**
 * Admin vua duyet mot ho so KYC (VERIFYING -> VERIFIED). Su kien Spring noi bo trong cung tien
 * trinh, khong qua RabbitMQ (xem ADR-005) - User publish (KycVerificationService.approve()),
 * module Notification lang nghe de bao Tasker da nop ho so biet (yeu cau nguoi dung 2026-10-28).
 */
public record KycApprovedEvent(UUID accountId) {
}
