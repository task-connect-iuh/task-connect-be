package vn.taskconnect.user.api.event;

import java.util.UUID;

/**
 * Admin vua tu choi mot chung chi, ho so ky nang cua category do quay lai REJECTED, kem ly do Admin
 * da nhap. Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - User
 * publish (TaskerSkillService.reject()), module Notification lang nghe de bao Tasker biet (yeu cau
 * nguoi dung 2026-10-28). categoryName mang san ten nhom dich vu de listener khong phai goi nguoc User.
 */
public record CertificationRejectedEvent(UUID accountId, UUID categoryId, String categoryName,
        String rejectionReason) {
}
