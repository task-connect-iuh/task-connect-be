package vn.taskconnect.payment.infrastructure;

import java.time.Instant;
import java.util.UUID;

/**
 * Noi dung JSON cua thong diep PaymentHeld (xem 00-architecture.md danh muc thong diep) - Payment
 * publish khi webhook PayOS xac nhan giu tien lan dau thanh cong (PENDING -> HELD). Payload PHANG,
 * khong chua entity JPA, khong chua du lieu dinh danh ca nhan (.claude/rules/13-async-messaging.md).
 * Day la DTO RIENG cua module Payment - module Task (consumer) tu dinh nghia lai DTO khop JSON nay
 * o phia no, KHONG import class nay (hop dong qua thong diep, khong phai qua api/dto Java).
 */
public record PaymentHeldEventPayload(UUID bookingId, Instant occurredAt) {
}
