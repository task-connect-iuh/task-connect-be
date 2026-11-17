package vn.taskconnect.complaint.api.event;

import java.util.UUID;

/**
 * Admin vua ra ket luan cho 1 khieu nai dang ARBITRATION (ComplaintFacadeImpl.giveVerdict()).
 * Ca Poster va Tasker deu can duoc bao - module Notification lang nghe 1 lan roi tu phat 2 thong
 * bao (1/ben). verdictType la ten cua VerdictType truyen duoi dang String de Notification khong
 * phai phu thuoc nguoc vao module Complaint. refundAmount chi khac null khi verdictType =
 * "REFUND_POSTER".
 */
public record ComplaintVerdictGivenEvent(UUID complaintId, UUID posterId, UUID taskerId, String verdictType,
        Long refundAmount) {
}
