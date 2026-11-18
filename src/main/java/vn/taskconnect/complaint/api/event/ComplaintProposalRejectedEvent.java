package vn.taskconnect.complaint.api.event;

import java.util.UUID;

/**
 * Mot de xuat thuong luong vua bi ben kia Tu choi (ComplaintFacadeImpl.rejectProposal()).
 * proposerIsPoster = true khi nguoi da gui de xuat (nguoi can duoc bao) la Poster - module
 * Notification dung de suy ra recipientRole cua proposerAccountId.
 */
public record ComplaintProposalRejectedEvent(UUID complaintId, UUID proposerAccountId, UUID rejecterAccountId,
        boolean proposerIsPoster) {
}
