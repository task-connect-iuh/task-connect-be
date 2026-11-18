package vn.taskconnect.notification.api.dto;

import java.util.UUID;
import vn.taskconnect.notification.api.NotificationRecipientRole;

/**
 * Du lieu de bao nguoi da gui 1 de xuat thuong luong biet de xuat do vua bi ben kia Tu choi
 * (ComplaintFacadeImpl.rejectProposal()) - recipientAccountId la CHINH nguoi da gui de xuat.
 */
public record ComplaintProposalRejectedNotice(UUID recipientAccountId, NotificationRecipientRole recipientRole,
        UUID complaintId, String rejecterName) {
}
