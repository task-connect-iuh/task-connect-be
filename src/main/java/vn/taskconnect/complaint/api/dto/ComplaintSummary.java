package vn.taskconnect.complaint.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.complaint.api.ComplaintOutcome;
import vn.taskconnect.complaint.api.ComplaintReason;
import vn.taskconnect.complaint.api.ComplaintStatus;
import vn.taskconnect.complaint.api.VerdictType;

/** Thong tin 1 khieu nai, tra cho module khac qua ComplaintFacade - xem Javadoc complaint.entity.Complaint. */
public record ComplaintSummary(
        UUID id,
        UUID bookingId,
        UUID posterId,
        UUID taskerId,
        ComplaintReason reason,
        String description,
        ComplaintOutcome requestedOutcome,
        Long requestedAmount,
        UUID refundBankAccountId,
        ComplaintStatus status,
        VerdictType verdictType,
        Long verdictRefundAmount,
        String verdictReason,
        Integer verdictSanctionDays,
        Instant negotiationExpiresAt,
        // Moc chuyen sang ARBITRATION (null neu chua tung escalate) - dung de Admin tinh dem
        // nguoc SLA 24h phan xu (xem Complaint.getEscalatedAt()).
        Instant escalatedAt,
        Instant createdAt,
        Instant updatedAt,
        // Them 2026-11-09 (lam lai khong hoan tien) - xem Javadoc Complaint.reopen().
        boolean isReopened,
        Instant reopenedAt,
        String reworkFailReason,
        List<String> reworkItems
) {
}
