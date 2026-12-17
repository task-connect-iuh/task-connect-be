package vn.taskconnect.notification.api;

/**
 * Loai 1 ban ghi trong trung tam thong bao (notification_items, UC17) - FE tu anh xa gia tri
 * nay sang icon rieng, khong luu icon trong DB (xem V89__create_notification_items_table.sql).
 * KHONG bao gom tin nhan chat - Chat co kenh/badge rieng, xem quyet dinh nguoi dung trong
 * docs/PROGRESS-NOTIFICATION-MODULE.md.
 */
public enum NotificationType {

    /** Co nguoi vua ung tuyen cong viec cua minh - bao cho Poster (Task.apply()). */
    TASK_APPLICATION_CREATED,

    /** Vua duoc Poster chon lam cong viec nay - bao cho Tasker (Task.confirm(), UC11). */
    TASK_ASSIGNED,

    /** Mot batch "Chi phi phat sinh" vua duoc Poster duyet - bao cho Tasker da dang batch do. */
    EXTRA_COST_APPROVED,

    /** Tasker vua bam "Bao da xong", dang cho Poster nghiem thu - bao cho Poster. */
    BOOKING_REPORTED_COMPLETED,

    /** Poster vua xac nhan hoan tat - bao cho Tasker, kem loi nhac danh gia (don tra tien mat: them nop phi nen tang, to vang) (2026-11-08). */
    BOOKING_COMPLETED,

    /** Tien vua duoc giai ngan that vao vi - bao cho Tasker, luon to vang (lien quan tien). */
    PAYMENT_RELEASED,

    /** Vua du dieu kien gui danh gia hai chieu (sau khi xac nhan hoan tat) - tu 2026-11-08 CHI bao Poster (Tasker da duoc nhac trong BOOKING_COMPLETED). */
    REVIEW_INVITED,

    /** Vua duoc ben kia gui danh gia - bao cho nguoi duoc danh gia (du danh gia minh gui truoc do chua). */
    REVIEW_RECEIVED,

    /** Cong viec vua dong (CLOSED) sau khi ca hai ben da danh gia xong - bao ca Poster lan Tasker. */
    TASK_CLOSED,

    /** Cong viec vua bi Poster huy (UC07, truoc khi ASSIGNED) - bao cho cac Tasker dang co don active bi huy theo. */
    TASK_CANCELLED,

    /** Co 1 de xuat gia moi gui trong kenh chat (ChatService.createPriceProposal(), UC16) - bao cho ben con lai, khong phai nguoi gui. */
    PRICE_PROPOSAL_CREATED,

    /** De xuat gia vua duoc ben kia Dong y (ChatService.acceptPriceProposal()) - bao cho chinh nguoi da gui de xuat. */
    PRICE_PROPOSAL_ACCEPTED,

    /** De xuat gia vua bi ben kia Tu choi (ChatService.rejectPriceProposal()) - bao cho chinh nguoi da gui de xuat. */
    PRICE_PROPOSAL_REJECTED,

    /** Tasker vua Rut ung tuyen/Khong quan tam nua (TaskApplicationService.withdraw()) - bao cho Poster chu task. */
    TASK_APPLICATION_WITHDRAWN,

    /** Don PENDING vua chuyen TIME_CHANGED_NEEDS_RECONFIRM vi Poster doi "Thoi gian mong muon" (TaskService.updateTask(), UC07 Tier 3) - bao cho Tasker cua don do, can xac nhan lai hoac rut. */
    TASK_TIME_CHANGED_NEEDS_RECONFIRM,

    /** Tasker vua xac nhan lai van nhan viec sau khi Poster doi gio (TaskApplicationService.reconfirmAfterTimeChange(), UC07 Tier 3) - bao cho Poster da doi gio ban dau. */
    TASK_TIME_RECONFIRMED,

    /** Poster tu choi thu cong 1 ung vien (TaskApplicationService.reject()) - bao cho Tasker cua don do. */
    TASK_APPLICATION_REJECTED,

    /** Don PENDING/INQUIRING/INVITED/TIME_CHANGED_NEEDS_RECONFIRM con lai tu dong chuyen REJECTED_AUTO khi Poster chon nguoi khac (TaskApplicationService.confirm(), UC11) - bao cho Tasker cua tung don thua. */
    TASK_APPLICATION_REJECTED_AUTO,

    /** Admin tu choi mot cong viec dang hau kiem (TaskService.rejectFlaggedTask()) - bao cho Poster chu task. */
    TASK_REJECTED_BY_ADMIN,

    /** Admin tu choi mot cong viec dang hau kiem, task dang OPEN nen co the da co don ung tuyen - bao cho tung Tasker con don active (PENDING/INQUIRING/INVITED/TIME_CHANGED_NEEDS_RECONFIRM) cua task do. */
    TASK_APPLICATION_REJECTED_BY_ADMIN,

    /** Co 1 de xuat doi lich lam viec moi gui trong kenh chat (ChatService.createRescheduleProposal(), UC16 muc 9) - bao cho ben con lai, khong phai nguoi gui. */
    RESCHEDULE_PROPOSAL_CREATED,

    /** De xuat doi lich vua duoc ben kia Dong y (ChatService.acceptRescheduleProposal()) - bao cho chinh nguoi da gui de xuat. */
    RESCHEDULE_PROPOSAL_ACCEPTED,

    /** De xuat doi lich vua bi ben kia Tu choi (ChatService.rejectRescheduleProposal()) - bao cho chinh nguoi da gui de xuat. */
    RESCHEDULE_PROPOSAL_REJECTED,

    /** Poster vua huy 1 booking dang CONFIRMED truoc gio hen (BookingFacadeImpl.cancelByPoster(), tinh nang moi) - bao cho Tasker da duoc chon. */
    BOOKING_CANCELLED_BY_POSTER,

    /** Het han chuyen khoan giu tien sau khi Poster bam "Chon nguoi nay", booking vua bi huy (PaymentEscrowExpiryJob, 2026-11-14) - CHI bao cho Poster, Tasker chua tung biet minh duoc chon (xem Javadoc EscrowPaymentExpiredEvent). */
    ESCROW_PAYMENT_EXPIRED,

    /** Poster vua moi truc tiep 1 Tasker nhan cong viec (TaskApplicationService.invite()) - bao cho Tasker duoc moi. Them 2026-11-16: truoc do luong nay CHI gui email, khong co thong bao trong app. */
    TASK_INVITE_RECEIVED,

    /** Tasker vua chap nhan loi moi truc tiep, don chuyen INVITED -> PENDING (TaskApplicationService.acceptInvite()) - bao cho Poster de ho bam "Chon nguoi nay". */
    TASK_INVITE_ACCEPTED,

    /** Tasker vua tu choi loi moi truc tiep (TaskApplicationService.declineInvite()) - bao cho Poster. */
    TASK_INVITE_DECLINED,

    /** Loi moi truc tiep tu dong het han vi Tasker im lang (TaskApplicationService.sweepExpiredInvites()) - CHI bao cho Poster, xem Javadoc TaskInviteExpiredEvent. */
    TASK_INVITE_EXPIRED,

    /** Poster tu thu hoi loi moi khi Tasker chua phan hoi (TaskApplicationService.revokeInvite()) - bao cho Tasker da nhan thong bao moi truoc do. */
    TASK_INVITE_REVOKED,

    /** De xuat doi lich chua duyet vua tu het han (ChatService.sweepExpiredRescheduleProposals(), 2026-11-16) - bao cho chinh nguoi da gui de xuat, gio hen van giu nguyen. */
    RESCHEDULE_PROPOSAL_EXPIRED,

    /** Tasker vua bam "Bat dau di chuyen" (BookingFacadeImpl.startMoving()) - bao cho Poster, vi tri Tasker xem duoc live (2026-10-28). */
    BOOKING_TASKER_MOVING,

    /** Tasker vua bam "Toi da den noi" (BookingFacadeImpl.markArrived()) - bao cho Poster (2026-10-28). */
    BOOKING_TASKER_ARRIVED,

    /** Admin vua duyet ho so KYC (KycVerificationService.approve()) - bao cho Tasker nop ho so (2026-10-28). */
    KYC_APPROVED,

    /** Admin vua tu choi ho so KYC (KycVerificationService.reject()) - bao cho Tasker nop ho so, kem ly do (2026-10-28). */
    KYC_REJECTED,

    /** Admin vua duyet chung chi, ho so ky nang cua category do chuyen VERIFIED (TaskerSkillService.approve()) - bao cho Tasker (2026-10-28). */
    CERTIFICATION_APPROVED,

    /** Admin vua tu choi chung chi (TaskerSkillService.reject()) - bao cho Tasker, kem ly do (2026-10-28). */
    CERTIFICATION_REJECTED,

    /** Tasker vua gui mot batch "Chi phi phat sinh" cho Poster duyet (TaskExtraCostService.submit()) - bao cho Poster (2026-10-28). */
    EXTRA_COST_SUBMITTED,

    /** Poster vua tu choi mot batch "Chi phi phat sinh" (TaskExtraCostService.reject()) - bao cho Tasker da gui batch do (2026-10-28). */
    EXTRA_COST_REJECTED,

    /**
     * Nhac lich lam viec 20:00 toi hom truoc ngay hen (BookingReminderJob, 2026-11-04) - gui CA Poster lan
     * Tasker (2 dong rieng), vai tro nguoi nhan suy theo task_id (RecipientRoleResolver).
     */
    BOOKING_SCHEDULE_REMINDER,

    /** Viec OPEN cua Poster vua qua gio hen ma con ung vien dang cho - bat dau an han, nhac doi gio hoac huy truoc khi viec tu dong het han (TaskExpiryService, 2026-11-13, V114). */
    TASK_OVERDUE,

    /** Viec Tasker da ung tuyen vua qua gio hen, Poster chua chon - chi thong tin cho Tasker dang cho (TaskExpiryService, 2026-11-13, V114). */
    TASK_OVERDUE_APPLICANT,

    /** Viec vua tu dong het han (EXPIRED) vi qua gio hen ma chua giao ai - bao ca Poster lan cac Tasker con don bi dong theo (2026-11-13, V114); vai tro suy theo task_id (RecipientRoleResolver). */
    TASK_EXPIRED,

    /** Co viec GAP moi phu hop nang luc cua Tasker dang bat "Nhan viec gap" (UrgentTaskPostedListener, 2026-11-15, V115) - chi bao Tasker. */
    TASK_URGENT_NEW,

    /** Poster vua mo khieu nai cho 1 booking COMPLETED (ComplaintFacadeImpl.fileComplaint(), 2026-11-17) - bao cho Tasker bi khieu nai. */
    COMPLAINT_FILED,

    /** Poster hoac Tasker vua gui 1 de xuat thuong luong (tien hoac lam lai) trong 1 khieu nai dang NEGOTIATING (ComplaintFacadeImpl.sendProposal(), 2026-11-17) - bao cho BEN CON LAI, khong phai nguoi gui. */
    COMPLAINT_PROPOSAL_RECEIVED,

    /** De xuat thuong luong vua bi ben kia Tu choi (ComplaintFacadeImpl.rejectProposal(), 2026-11-17) - bao cho chinh nguoi da gui de xuat. */
    COMPLAINT_PROPOSAL_REJECTED,

    /** Admin vua ra ket luan cho 1 khieu nai dang ARBITRATION (ComplaintFacadeImpl.giveVerdict(), 2026-11-17) - bao CA Poster lan Tasker (2 dong rieng, cung type). */
    COMPLAINT_VERDICT_GIVEN,

    /** Da qua booking_no_show_warning_minutes sau scheduledAt ma Tasker chua bam "Toi da den noi" (BookingNoShowWarningJob, V152, 2026-12-17) - chi bao Tasker. */
    BOOKING_NO_SHOW_WARNING,

    /** Booking vua bi huy vi Tasker khong den gio hen - he thong tu dong huy (BookingNoShowAutoCancelJob) HOAC Poster tu bam "Huy booking" sau gio hen (BookingFacadeImpl.cancelForNoShowByPoster(), V152, 2026-12-17) - chi bao Poster. */
    BOOKING_CANCELLED_NO_SHOW,

    /** Tasker vua bi ghi nhan 1 vi pham (khong den gio hen hoac tu huy giua chung) - noi dung khac nhau tuy canh bao lan dau hay khoa 3 ngay (UserFacade.recordViolation(), V152, 2026-12-17) - chi bao Tasker. */
    TASKER_VIOLATION_RECORDED,

    /** Booking vua bi Tasker tu huy giua chung (MOVING/ARRIVED/WORKING) vi ly do ca nhan (BookingFacadeImpl.cancelMidJobByTasker(), V152, 2026-12-17) - chi bao Poster. */
    BOOKING_CANCELLED_MID_JOB
}
