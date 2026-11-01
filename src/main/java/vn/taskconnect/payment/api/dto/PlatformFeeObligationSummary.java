package vn.taskconnect.payment.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;

/**
 * Thong tin nghia vu nop phi nen tang cho 1 booking tra tien mat, tra cho module Booking qua
 * PaymentFacade - xem Javadoc payment.entity.PlatformFeeObligation.
 */
public record PlatformFeeObligationSummary(
        UUID id,
        UUID bookingId,
        long amount,
        PlatformFeeObligationStatus status,
        Instant dueAt,
        String checkoutUrl
) {
}
