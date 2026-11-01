package vn.taskconnect.notification.api;

/**
 * Loai 1 ban ghi trong trung tam thong bao (notification_items, UC17) - FE tu anh xa gia tri
 * nay sang icon rieng, khong luu icon trong DB (xem V66__create_notification_items_table.sql).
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

    /** Poster vua xac nhan hoan tat (nghiem thu) - bao cho Tasker. */
    BOOKING_COMPLETED,

    /** Tien vua duoc giai ngan that vao vi - bao cho Tasker, luon to vang (lien quan tien). */
    PAYMENT_RELEASED,

    /** Vua du dieu kien gui danh gia hai chieu (sau khi nghiem thu) - bao ca Poster lan Tasker. */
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

    /** Poster vua moi truc tiep Tasker lam mot cong viec (TaskerInviteService.create(), UC09) - bao cho Tasker trong app, bo sung cho email da co (2026-10-28). */
    TASKER_INVITE_RECEIVED,

    /** Tasker vua chap nhan loi moi truc tiep (TaskerInviteService.accept()) - task da ASSIGNED, booking da tao - bao cho Poster da moi (2026-10-28). */
    TASKER_INVITE_ACCEPTED,

    /** Tasker vua tu choi loi moi truc tiep (TaskerInviteService.decline()) - bao cho Poster da moi (2026-10-28). */
    TASKER_INVITE_DECLINED,

    /** Tasker vua gui mot batch "Chi phi phat sinh" cho Poster duyet (TaskExtraCostService.submit()) - bao cho Poster (2026-10-28). */
    EXTRA_COST_SUBMITTED,

    /** Poster vua tu choi mot batch "Chi phi phat sinh" (TaskExtraCostService.reject()) - bao cho Tasker da gui batch do (2026-10-28). */
    EXTRA_COST_REJECTED
}
