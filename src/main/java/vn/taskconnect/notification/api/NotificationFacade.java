package vn.taskconnect.notification.api;

import vn.taskconnect.notification.api.dto.BookingCompletedNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledByPosterNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledMidJobNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledNoShowNotice;
import vn.taskconnect.notification.api.dto.BookingNoShowWarningNotice;
import vn.taskconnect.notification.api.dto.BookingReportedCompletedNotice;
import vn.taskconnect.notification.api.dto.BookingScheduleReminderNotice;
import vn.taskconnect.notification.api.dto.BookingTaskerArrivedNotice;
import vn.taskconnect.notification.api.dto.BookingTaskerStartedMovingNotice;
import vn.taskconnect.notification.api.dto.EmailChangedNotice;
import vn.taskconnect.notification.api.dto.EmailOtpMessage;
import vn.taskconnect.notification.api.dto.CertificationApprovedNotice;
import vn.taskconnect.notification.api.dto.CertificationRejectedNotice;
import vn.taskconnect.notification.api.dto.ComplaintFiledNotice;
import vn.taskconnect.notification.api.dto.ComplaintProposalReceivedNotice;
import vn.taskconnect.notification.api.dto.ComplaintProposalRejectedNotice;
import vn.taskconnect.notification.api.dto.ComplaintVerdictGivenNotice;
import vn.taskconnect.notification.api.dto.EscrowPaymentExpiredNotice;
import vn.taskconnect.notification.api.dto.ExtraCostApprovedNotice;
import vn.taskconnect.notification.api.dto.ExtraCostRejectedNotice;
import vn.taskconnect.notification.api.dto.ExtraCostSubmittedNotice;
import vn.taskconnect.notification.api.dto.KycApprovedNotice;
import vn.taskconnect.notification.api.dto.KycRejectedNotice;
import vn.taskconnect.notification.api.dto.NewDeviceLoginNotice;
import vn.taskconnect.notification.api.dto.PasswordChangedNotice;
import vn.taskconnect.notification.api.dto.PaymentReleasedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalAcceptedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalCreatedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalRejectedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalAcceptedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalCreatedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalExpiredNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalRejectedNotice;
import vn.taskconnect.notification.api.dto.ReviewInvitedNotice;
import vn.taskconnect.notification.api.dto.ReviewReceivedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationCreatedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedAutoNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationWithdrawnNotice;
import vn.taskconnect.notification.api.dto.TaskAssignedNotice;
import vn.taskconnect.notification.api.dto.TaskCancelledNotice;
import vn.taskconnect.notification.api.dto.TaskExpiredNotice;
import vn.taskconnect.notification.api.dto.TaskOverdueNotice;
import vn.taskconnect.notification.api.dto.TaskUrgentNotice;
import vn.taskconnect.notification.api.dto.TaskClosedNotice;
import vn.taskconnect.notification.api.dto.TaskTimeChangedNotice;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.notification.api.dto.TaskTimeReconfirmedNotice;
import vn.taskconnect.notification.api.dto.TaskerViolationRecordedNotice;

/**
 * Be mat cong khai duy nhat cua module Notification. Module khac chi duoc goi qua day,
 * cam import entity/service/infrastructure ben trong module Notification.
 */
public interface NotificationFacade {

    /**
     * Gui ma xac minh email. Goi dong bo (khong ra JMS/broker), nhung ban than method
     * nay luon duoc goi tu mot luong da tach khoi request HTTP (xem
     * EmailVerificationRequestedListener trong module Auth), nen SMTP khong bao gio nam
     * trong transaction nghiep vu va khong keo dai thoi gian phan hoi API.
     *
     * <p>Khong bao gio nem exception ra ngoai: nguoi goi (listener bat dong bo) khong co
     * cach nao phan hoi loi ve lai request HTTP da tra loi tu truoc. That bai gui mail
     * duoc nuot va ghi log ben trong, nguoi dung khac phuc bang chuc nang gui lai ma.
     */
    void sendEmailVerificationOtp(EmailOtpMessage message);

    /**
     * Gui ma OTP dat lai mat khau. Cung dieu kien goi va cung cam ket khong nem exception
     * nhu {@link #sendEmailVerificationOtp(EmailOtpMessage)} - xem Javadoc do de biet ly do.
     */
    void sendPasswordResetOtp(EmailOtpMessage message);

    /**
     * Gui ma OTP dang nhap buoc 2 (xac thuc hai lop qua email, V109). Cung dieu kien goi va cam ket khong nem
     * exception nhu sendEmailVerificationOtp.
     */
    void sendLoginOtp(EmailOtpMessage message);

    /**
     * Gui ma OTP xac minh quyen so huu email HIEN TAI - buoc 1 cua luong doi email. Cung
     * dieu kien goi va cam ket khong nem exception nhu sendEmailVerificationOtp.
     */
    void sendEmailChangeOldOtp(EmailOtpMessage message);

    /**
     * Gui ma OTP xac minh quyen so huu email MOI - buoc 2 cua luong doi email. Cung dieu
     * kien goi va cam ket khong nem exception nhu sendEmailVerificationOtp.
     */
    void sendEmailChangeNewOtp(EmailOtpMessage message);

    /**
     * Gui 2 thong bao sau khi doi email thanh cong: email cu nhan tin bao da doi (kem email
     * moi rut gon), email moi nhan tin chuc mung. Khong nem exception - loi gui mail nao
     * cung chi duoc log, khong lam gian doan luong con lai.
     */
    void sendEmailChangedNotices(EmailChangedNotice notice);

    /**
     * Bao Tasker biet ho vua duoc mot Poster moi truc tiep nhan mot cong viec (luong "Poster
     * moi Tasker", xem TaskInviteCreatedEvent) - ghi 1 dong notification_items VA gui 1 email.
     *
     * <p>Thay cho notifyTaskerInvited() cua module Matching (da xoa 2026-11-16 cung voi ca
     * luong moi trung lap, xem docs/PROGRESS-AI-MATCHING-MODULE.md). Khac biet: method cu CHI
     * gui email - Tasker khong he thay loi moi o chuong thong bao trong app.
     */
    void notifyTaskInviteReceived(TaskInviteNotice notice);

    /** Ghi 1 thong bao cho Poster khi Tasker chap nhan loi moi truc tiep (don chuyen INVITED -> PENDING). */
    void notifyTaskInviteAccepted(TaskInviteNotice notice);

    /** Ghi 1 thong bao cho Poster khi Tasker tu choi loi moi truc tiep. */
    void notifyTaskInviteDeclined(TaskInviteNotice notice);

    /** Ghi 1 thong bao cho Poster khi loi moi truc tiep tu dong het han vi Tasker im lang. */
    void notifyTaskInviteExpired(TaskInviteNotice notice);

    /** Ghi 1 thong bao cho Tasker khi Poster tu thu hoi loi moi ho chua phan hoi. */
    void notifyTaskInviteRevoked(TaskInviteNotice notice);

    /**
     * Ghi 1 dong vao trung tam thong bao (UC17, notification_items) khi co Tasker vua ung
     * tuyen - bao cho Poster chu task. Khac 9 method ben duoi o viec day la method DAU TIEN ghi
     * DB thay vi gui email - xem ADR-005 (deviation co kiem soat, khong qua RabbitMQ) va Javadoc
     * NotificationFacadeImpl ve ly do chung cho ca 10 method nay.
     */
    void notifyTaskApplicationCreated(TaskApplicationCreatedNotice notice);

    /** Ghi 1 thong bao "duoc chon lam viec" cho Tasker vua duoc Poster chon o UC11. */
    void notifyTaskAssigned(TaskAssignedNotice notice);

    /** Ghi 1 thong bao "phat sinh duoc duyet" cho Tasker vua co 1 batch Chi phi phat sinh duoc Poster duyet. */
    void notifyExtraCostApproved(ExtraCostApprovedNotice notice);

    /** Ghi 1 thong bao "chua nghiem thu" cho Poster khi Tasker vua bao da xong (chung 1 su kien voi "chua nghiem thu", quyet dinh nguoi dung). */
    void notifyBookingReportedCompleted(BookingReportedCompletedNotice notice);

    /** Ghi 1 thong bao "Tasker dang di chuyen" cho Poster khi Tasker vua bam "Bat dau di chuyen". */
    void notifyBookingTaskerStartedMoving(BookingTaskerStartedMovingNotice notice);

    /** Ghi 1 thong bao "Tasker da den noi" cho Poster khi Tasker vua bam "Toi da den noi". */
    void notifyBookingTaskerArrived(BookingTaskerArrivedNotice notice);

    /**
     * Ghi 1 thong bao "nguoi dang da xac nhan hoan tat" cho Tasker (2026-11-08): don giu tien qua he thong
     * kem loi nhac danh gia, don tra tien mat kem loi nhac nop phi nen tang + danh gia (to vang, lien quan tien).
     */
    void notifyBookingCompleted(BookingCompletedNotice notice);

    /** Ghi 1 thong bao "da huy lich hen" cho Tasker khi Poster vua huy 1 booking dang CONFIRMED truoc gio hen. */
    void notifyBookingCancelledByPoster(BookingCancelledByPosterNotice notice);

    /** Ghi 1 thong bao "het han chuyen khoan giu tien" cho POSTER khi booking PENDING_ESCROW vua bi huy - khong phai thong bao tien (Poster chua bi tru dong nao), xem Javadoc EscrowPaymentExpiredEvent. */
    void notifyEscrowPaymentExpired(EscrowPaymentExpiredNotice notice);

    /** Ghi 1 thong bao "nhan tien" cho Tasker - luon to vang (lien quan tien, rule 20-design-system.md). */
    void notifyPaymentReleased(PaymentReleasedNotice notice);

    /** Ghi 1 thong bao "duoc moi danh gia" cho 1 ben (goi rieng cho tung ben, 2 lan cho 1 cong viec vua nghiem thu). */
    void notifyReviewInvited(ReviewInvitedNotice notice);

    /** Ghi 1 thong bao "duoc danh gia" cho nguoi vua duoc ben kia gui danh gia - khong lo diem so (xem Javadoc ReviewReceivedNotice). */
    void notifyReviewReceived(ReviewReceivedNotice notice);

    /** Ghi 1 thong bao "viec da dong" cho 1 ben (goi rieng cho tung ben) sau khi ca hai da danh gia xong. */
    void notifyTaskClosed(TaskClosedNotice notice);

    /** Ghi 1 thong bao "viec da bi huy" cho 1 Tasker co don bi huy theo khi Poster huy ca cong viec (UC07). */
    void notifyTaskCancelled(TaskCancelledNotice notice);

    /** Ghi 1 thong bao "viec da qua gio hen, dang trong an han" cho 1 nguoi (Poster nhac doi gio/huy, Tasker dang cho chi thong tin). */
    void notifyTaskOverdue(TaskOverdueNotice notice);

    /** Ghi 1 thong bao "viec da tu dong het han" cho 1 nguoi (Poster hoac Tasker con don bi dong theo). */
    void notifyTaskExpired(TaskExpiredNotice notice);

    /** Ghi 1 thong bao "co viec gap moi phu hop" cho 1 Tasker dang bat "Nhan viec gap" (2026-11-15). */
    void notifyTaskUrgent(TaskUrgentNotice notice);

    /** Ghi 1 thong bao "co de xuat gia moi" cho ben con lai (khong phai nguoi gui) trong kenh chat cua don ung tuyen. */
    void notifyPriceProposalCreated(PriceProposalCreatedNotice notice);

    /** Ghi 1 thong bao "de xuat duoc dong y" cho chinh nguoi da gui de xuat gia. */
    void notifyPriceProposalAccepted(PriceProposalAcceptedNotice notice);

    /** Ghi 1 thong bao "de xuat bi tu choi" cho chinh nguoi da gui de xuat gia. */
    void notifyPriceProposalRejected(PriceProposalRejectedNotice notice);

    /** Ghi 1 thong bao "Tasker rut ung tuyen" cho Poster chu task. */
    void notifyTaskApplicationWithdrawn(TaskApplicationWithdrawnNotice notice);

    /** Ghi 1 thong bao "can xac nhan lai thoi gian" cho Tasker co don PENDING vua chuyen TIME_CHANGED_NEEDS_RECONFIRM vi Poster doi "Thoi gian mong muon" (UC07 Tier 3). */
    void notifyTaskTimeChangedNeedsReconfirm(TaskTimeChangedNotice notice);

    /** Ghi 1 thong bao "Tasker van giu lich" cho Poster sau khi chinh Poster doi gio va Tasker vua xac nhan lai (UC07 Tier 3). */
    void notifyTaskTimeReconfirmed(TaskTimeReconfirmedNotice notice);

    /** Ghi 1 thong bao "ung tuyen bi tu choi" cho Tasker khi Poster tu choi thu cong don cua ho. */
    void notifyTaskApplicationRejected(TaskApplicationRejectedNotice notice);

    /** Ghi 1 thong bao "da giao cho nguoi khac" cho tung Tasker thua khi Poster chon xong nguoi khac (UC11). */
    void notifyTaskApplicationRejectedAuto(TaskApplicationRejectedAutoNotice notice);

    /** Ghi 1 thong bao "co de xuat doi lich moi" cho ben con lai (khong phai nguoi gui) trong kenh chat cua don ung tuyen. */
    void notifyRescheduleProposalCreated(RescheduleProposalCreatedNotice notice);

    /** Ghi 1 thong bao "de xuat doi lich duoc dong y" cho chinh nguoi da gui de xuat. */
    void notifyRescheduleProposalAccepted(RescheduleProposalAcceptedNotice notice);

    /** Ghi 1 thong bao "de xuat doi lich bi tu choi" cho chinh nguoi da gui de xuat. */
    void notifyRescheduleProposalRejected(RescheduleProposalRejectedNotice notice);

    /**
     * Ghi 1 thong bao "de xuat doi lich da het han" cho chinh nguoi da gui de xuat, dong thoi danh dau da doc thong bao
     * "de xuat doi lich" cu cua ben con lai (de xuat khong con y nghia, ben do khong duoc bao them).
     */
    void notifyRescheduleProposalExpired(RescheduleProposalExpiredNotice notice);

    /** Ghi 1 thong bao "ho so KYC da duoc duyet" cho Tasker da nop ho so (2026-10-28). */
    void notifyKycApproved(KycApprovedNotice notice);

    /** Ghi 1 thong bao "ho so KYC bi tu choi" kem ly do cho Tasker da nop ho so (2026-10-28). */
    void notifyKycRejected(KycRejectedNotice notice);

    /** Ghi 1 thong bao "chung chi da duoc duyet" cho Tasker da nop chung chi (2026-10-28). */
    void notifyCertificationApproved(CertificationApprovedNotice notice);

    /** Ghi 1 thong bao "chung chi bi tu choi" kem ly do cho Tasker da nop chung chi (2026-10-28). */
    void notifyCertificationRejected(CertificationRejectedNotice notice);


    /** Ghi 1 thong bao "Tasker gui chi phi phat sinh can duyet" cho Poster chu task (2026-10-28). */
    void notifyExtraCostSubmitted(ExtraCostSubmittedNotice notice);

    /** Ghi 1 thong bao "Poster tu choi chi phi phat sinh" cho Tasker da gui batch do (2026-10-28). */
    void notifyExtraCostRejected(ExtraCostRejectedNotice notice);

    /**
     * Ghi 2 thong bao nhac lich lam viec ngay mai - 1 cho Tasker (gio co mat + dia chi), 1 cho Poster (Tasker
     * nao se den, luc may gio) - goi tu BookingScheduleReminderListener (2026-11-04).
     */
    void notifyBookingScheduleReminder(BookingScheduleReminderNotice notice);

    /**
     * Gui email canh bao "mat khau vua duoc doi" toi chinh chu tai khoan (2026-10-28). Cung cam ket
     * khong nem exception nhu sendEmailChangedNotices - loi gui mail chi duoc log.
     */
    void sendPasswordChangedNotice(PasswordChangedNotice notice);

    /**
     * Gui email canh bao "dang nhap tu thiet bi la" toi chinh chu tai khoan (2026-11-10). Cung cam ket khong nem
     * exception - loi gui mail chi duoc log.
     */
    void sendNewDeviceLoginNotice(NewDeviceLoginNotice notice);

    /** Ghi 1 thong bao "Co khieu nai moi" cho Tasker bi khieu nai (ComplaintFacadeImpl.fileComplaint(), 2026-11-17). */
    void notifyComplaintFiled(ComplaintFiledNotice notice);

    /** Ghi 1 thong bao "Co de xuat thuong luong moi" cho ben KHONG gui de xuat (ComplaintFacadeImpl.sendProposal(), 2026-11-17). */
    void notifyComplaintProposalReceived(ComplaintProposalReceivedNotice notice);

    /** Ghi 1 thong bao "De xuat thuong luong bi tu choi" cho chinh nguoi da gui de xuat (ComplaintFacadeImpl.rejectProposal(), 2026-11-17). */
    void notifyComplaintProposalRejected(ComplaintProposalRejectedNotice notice);

    /** Ghi 1 thong bao "Admin da ra ket luan khieu nai" cho 1 ben (Poster hoac Tasker) - goi 2 lan/ben (ComplaintFacadeImpl.giveVerdict(), 2026-11-17). */
    void notifyComplaintVerdictGiven(ComplaintVerdictGivenNotice notice);

    /** Ghi 1 thong bao canh bao cho Tasker khi da qua gio hen ma chua bam "Toi da den noi" (V152, 2026-12-17). */
    void notifyBookingNoShowWarning(BookingNoShowWarningNotice notice);

    /** Ghi 1 thong bao "booking bi huy vi khong den gio hen" cho Poster (tu dong hoac Poster tu bam huy, V152, 2026-12-17). */
    void notifyBookingCancelledNoShow(BookingCancelledNoShowNotice notice);

    /**
     * Ghi 1 thong bao cho Tasker biet vua bi ghi nhan 1 vi pham (khong den gio hen hoac tu huy
     * giua chung) - dung chung cho ca 2 luong, noi dung re nhanh theo sanctioned (V152, 2026-12-17).
     */
    void notifyTaskerViolationRecorded(TaskerViolationRecordedNotice notice);

    /** Ghi 1 thong bao "booking bi Tasker tu huy giua chung" cho Poster (MOVING/ARRIVED/WORKING, V152, 2026-12-17). */
    void notifyBookingCancelledMidJob(BookingCancelledMidJobNotice notice);
}
