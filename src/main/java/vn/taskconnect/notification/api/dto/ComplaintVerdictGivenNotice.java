package vn.taskconnect.notification.api.dto;

import java.util.UUID;
import vn.taskconnect.notification.api.NotificationRecipientRole;

/**
 * Du lieu de bao 1 ben (Poster hoac Tasker) biet Admin vua ra ket luan cho khieu nai dang
 * ARBITRATION (ComplaintFacadeImpl.giveVerdict()) - goi 2 lan (1 lan/ben) voi cung complaintId.
 * verdictType la ten cua vn.taskconnect.complaint.api.VerdictType ("REFUND_POSTER"/"REQUIRE_REDO"/
 * "REJECT_COMPLAINT") truyen duoi dang String de module Notification khong phai phu thuoc nguoc
 * vao module Complaint. refundAmount chi khac null khi verdictType = "REFUND_POSTER".
 */
public record ComplaintVerdictGivenNotice(UUID recipientAccountId, NotificationRecipientRole recipientRole,
        UUID complaintId, String verdictType, Long refundAmount) {
}
