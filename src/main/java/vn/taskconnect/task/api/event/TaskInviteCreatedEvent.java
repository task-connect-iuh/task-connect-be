package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Poster vua moi truc tiep mot Tasker nhan cong viec (TaskApplicationService.invite(), UC09).
 * Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - module
 * Notification lang nghe de bao TASKER biet minh duoc moi (UC17).
 *
 * <p>Thay the TaskerInviteCreatedEvent cua module Matching (da xoa 2026-11-16 khi hop nhat
 * luong moi ve module Task, xem docs/PROGRESS-AI-MATCHING-MODULE.md) - khac biet quan trong:
 * su kien cu CHI dan den 1 email, su kien nay ghi ca 1 dong notification_items (thong bao
 * trong app) vi truoc day Tasker khong he thay loi moi o chuong thong bao.
 */
public record TaskInviteCreatedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
