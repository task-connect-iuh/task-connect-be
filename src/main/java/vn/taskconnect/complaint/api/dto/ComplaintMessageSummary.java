package vn.taskconnect.complaint.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.complaint.api.ComplaintMessageType;
import vn.taskconnect.complaint.api.ProposalStatus;

/** Thong tin 1 dong trong luong thuong luong/phan xu, tra cho module khac qua ComplaintFacade. */
public record ComplaintMessageSummary(
        UUID id,
        UUID complaintId,
        UUID senderAccountId,
        ComplaintMessageType messageType,
        String body,
        Long proposalAmount,
        ProposalStatus proposalStatus,
        UUID evidenceRequestTargetUserId,
        Instant evidenceRequestDueAt,
        boolean evidenceRequestAnswered,
        boolean evidenceRequestPrivate,
        List<AttachmentSummary> attachments,
        Instant createdAt
) {
    public record AttachmentSummary(UUID id, String fileUrl, String fileType, long fileSizeBytes) {
    }
}
