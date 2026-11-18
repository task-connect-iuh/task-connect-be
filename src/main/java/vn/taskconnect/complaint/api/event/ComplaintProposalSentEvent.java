package vn.taskconnect.complaint.api.event;

import java.util.UUID;

/**
 * Mot ben (Poster hoac Tasker) vua gui 1 de xuat thuong luong trong khieu nai dang NEGOTIATING
 * (ComplaintFacadeImpl.sendProposal()). senderIsPoster = true khi nguoi gui la Poster - module
 * Notification dung de suy ra recipientId/recipientRole la ben con lai ma khong can import
 * ComplaintFacade (xem ADR-005). amount bi bo qua khi isRedoOffer = true.
 */
public record ComplaintProposalSentEvent(UUID complaintId, UUID posterId, UUID taskerId, UUID senderId,
        boolean senderIsPoster, boolean isRedoOffer, long amount) {
}
