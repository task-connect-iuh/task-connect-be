package vn.taskconnect.payment.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * 1 dong outbox (payment_outbox_messages) chua xu ly, da giai ma san bookingId tu payload JSON -
 * tra ve qua PaymentFacade.pollUnpublishedEscrowEvents() de module Task tu doc va xu ly truc tiep
 * trong cung process (quyet dinh nguoi dung 2026-10-15, bo RabbitMQ - modular monolith chay 1
 * tien trinh duy nhat khong can broker mang de goi ham noi bo giua 2 module; van giu nguyen bang
 * outbox de dam bao ghi nghiep vu + ghi "y dinh bao Task" la 1 giao dich DB duy nhat, va van giu
 * nguyen co che dedupe/retry o phia Task, chi bo phan "van chuyen qua mang" la thua).
 */
public record PendingEscrowEvent(UUID id, UUID bookingId, String eventType, Instant occurredAt) {
}
