package vn.taskconnect.complaint.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.complaint.api.RefundObligationStatus;

/** Thong tin nghia vu hoan tien cua 1 khieu nai, tra cho module khac qua ComplaintFacade. */
public record RefundObligationSummary(
        UUID id,
        UUID complaintId,
        UUID bookingId,
        UUID taskerId,
        UUID posterId,
        long totalRefundAmount,
        long taskerPaymentAmount,
        long platformContributionAmount,
        long paidAmount,
        RefundObligationStatus status,
        Instant dueAt,
        String checkoutUrl,
        Instant createdAt,
        Instant paidAt,
        Instant refundedAt
) {
}
