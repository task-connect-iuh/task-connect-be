package vn.taskconnect.notification.api;

import vn.taskconnect.notification.api.dto.BookingCompletedNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledByPosterNotice;
import vn.taskconnect.notification.api.dto.BookingReportedCompletedNotice;
import vn.taskconnect.notification.api.dto.EmailChangedNotice;
import vn.taskconnect.notification.api.dto.EmailOtpMessage;
import vn.taskconnect.notification.api.dto.EscrowPaymentExpiredNotice;
import vn.taskconnect.notification.api.dto.ExtraCostApprovedNotice;
import vn.taskconnect.notification.api.dto.PaymentReleasedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalAcceptedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalCreatedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalRejectedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalAcceptedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalCreatedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalRejectedNotice;
import vn.taskconnect.notification.api.dto.ReviewInvitedNotice;
import vn.taskconnect.notification.api.dto.ReviewReceivedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationCreatedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedAutoNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationWithdrawnNotice;
import vn.taskconnect.notification.api.dto.TaskAssignedNotice;
import vn.taskconnect.notification.api.dto.TaskCancelledNotice;
import vn.taskconnect.notification.api.dto.TaskClosedNotice;
import vn.taskconnect.notification.api.dto.TaskTimeChangedNotice;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.notification.api.dto.TaskTimeReconfirmedNotice;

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

    /** Ghi 1 thong bao "da nghiem thu" cho Tasker khi Poster vua xac nhan hoan tat. */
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
}
