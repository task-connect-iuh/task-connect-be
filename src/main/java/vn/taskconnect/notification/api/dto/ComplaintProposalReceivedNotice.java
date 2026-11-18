package vn.taskconnect.notification.api.dto;

import java.util.UUID;
import vn.taskconnect.notification.api.NotificationRecipientRole;

/**
 * Du lieu de bao mot ben (Poster hoac Tasker) biet ben con lai vua gui 1 de xuat thuong luong
 * trong khieu nai dang NEGOTIATING (ComplaintFacadeImpl.sendProposal()). isRedoOffer=true nghia la
 * de xuat "lam lai, khong hoan tien" - amount bi bo qua trong truong hop nay.
 */
public record ComplaintProposalReceivedNotice(UUID recipientAccountId, NotificationRecipientRole recipientRole,
        UUID complaintId, String senderName, boolean isRedoOffer, long amount) {
}
