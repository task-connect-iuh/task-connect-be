package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Poster da bam "Chon nguoi nay" nhung khong chuyen khoan kip trong
 * admin.system_parameters.escrow_payment_timeout_minutes, booking vua bi huy (PENDING_ESCROW ->
 * CANCELLED boi PaymentEscrowExpiryJob -> PaymentFailed -> cancelAfterEscrowFailed()). Su kien
 * Spring noi bo trong cung tien trinh, KHONG them thong diep outbox moi (danh muc thong diep o
 * 00-architecture.md giu nguyen) - cung cach TaskAssignedEvent/TaskCancelledEvent dang lam, xem
 * ADR-005.
 *
 * <p>CHI bao cho POSTER. Tasker KHONG duoc bao gi ca: ho chua bao gio biet minh da duoc chon -
 * thong bao TASK_ASSIGNED chi phat o finalizeAssignment(), tuc sau khi giu tien THANH CONG, va
 * hasBooking phia FE cung co tinh loai PENDING_ESCROW ra (xem isActiveBooking()). Bao "lich hen cua
 * ban vua bi huy" cho mot nguoi chua tung biet minh co lich hen la noi sai.
 */
public record EscrowPaymentExpiredEvent(UUID applicationId, UUID taskId, UUID posterId) {
}
