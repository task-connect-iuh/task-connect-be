package vn.taskconnect.user.api.event;

import java.util.UUID;

/**
 * Admin vua tu choi mot ho so KYC (VERIFYING -> REJECTED), kem ly do Admin da nhap. Su kien Spring
 * noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - User publish
 * (KycVerificationService.reject()), module Notification lang nghe de bao Tasker da nop ho so biet
 * (yeu cau nguoi dung 2026-10-28). Ly do la van ban Admin tu nhap, khong phai du lieu dinh danh
 * tren giay to nen duoc phep nam trong payload.
 */
public record KycRejectedEvent(UUID accountId, String rejectionReason) {
}
