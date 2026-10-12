package vn.taskconnect.payment.infrastructure;

import java.time.Instant;
import java.util.UUID;

/**
 * Noi dung JSON cua thong diep PaymentFailed (xem 00-architecture.md danh muc thong diep) -
 * Payment publish khi escrow con PENDING het han thanh toan (PENDING -> FAILED). Xem Javadoc
 * PaymentHeldEventPayload ve quy uoc DTO rieng tung phia.
 */
public record PaymentFailedEventPayload(UUID bookingId, Instant occurredAt) {
}
