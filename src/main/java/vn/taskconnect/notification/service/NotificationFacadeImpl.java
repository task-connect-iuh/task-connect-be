package vn.taskconnect.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.NotificationType;
import vn.taskconnect.notification.api.dto.BookingCompletedNotice;
import vn.taskconnect.notification.api.dto.BookingReportedCompletedNotice;
import vn.taskconnect.notification.api.dto.BookingTaskerArrivedNotice;
import vn.taskconnect.notification.api.dto.BookingTaskerStartedMovingNotice;
import vn.taskconnect.notification.api.dto.EmailChangedNotice;
import vn.taskconnect.notification.api.dto.EmailOtpMessage;
import vn.taskconnect.notification.api.dto.CertificationApprovedNotice;
import vn.taskconnect.notification.api.dto.CertificationRejectedNotice;
import vn.taskconnect.notification.api.dto.ExtraCostApprovedNotice;
import vn.taskconnect.notification.api.dto.ExtraCostRejectedNotice;
import vn.taskconnect.notification.api.dto.ExtraCostSubmittedNotice;
import vn.taskconnect.notification.api.dto.KycApprovedNotice;
import vn.taskconnect.notification.api.dto.KycRejectedNotice;
import vn.taskconnect.notification.api.dto.PasswordChangedNotice;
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
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedByAdminNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationRejectedNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationWithdrawnNotice;
import vn.taskconnect.notification.api.dto.TaskAssignedNotice;
import vn.taskconnect.notification.api.dto.TaskCancelledNotice;
import vn.taskconnect.notification.api.dto.TaskClosedNotice;
import vn.taskconnect.notification.api.dto.TaskRejectedByAdminNotice;
import vn.taskconnect.notification.api.dto.TaskTimeChangedNotice;
import vn.taskconnect.notification.api.dto.TaskTimeReconfirmedNotice;
import vn.taskconnect.notification.api.dto.TaskerInviteAcceptedNotice;
import vn.taskconnect.notification.api.dto.TaskerInviteDeclinedNotice;
import vn.taskconnect.notification.api.dto.TaskerInviteNotice;
import vn.taskconnect.notification.api.dto.TaskerInviteReceivedNotice;
import vn.taskconnect.notification.entity.NotificationItem;
import vn.taskconnect.notification.infrastructure.EmailDeliveryException;
import vn.taskconnect.notification.infrastructure.EmailOtpTemplate;
import vn.taskconnect.notification.infrastructure.EmailSender;
import vn.taskconnect.notification.infrastructure.NotificationRealtimePublisher;
import vn.taskconnect.notification.repository.NotificationItemRepository;

@Service
class NotificationFacadeImpl implements NotificationFacade {

    private static final Logger log = LoggerFactory.getLogger(NotificationFacadeImpl.class);

    private final EmailSender emailSender;
    private final EmailOtpTemplate template;
    private final NotificationItemRepository itemRepository;
    private final NotificationRealtimePublisher realtimePublisher;
    private final Clock clock;
    // Dung de ghi san DA DOC cho 3 loai PRICE_PROPOSAL_* khi nguoi nhan dang mo san kenh chat
    // lien quan - xem Javadoc ChatFacade.isViewingChannel() va 3 method notifyPriceProposal*.
    private final ChatFacade chatFacade;

    NotificationFacadeImpl(EmailSender emailSender, EmailOtpTemplate template,
            NotificationItemRepository itemRepository, NotificationRealtimePublisher realtimePublisher,
            ChatFacade chatFacade, Clock clock) {
        this.emailSender = emailSender;
        this.template = template;
        this.itemRepository = itemRepository;
        this.realtimePublisher = realtimePublisher;
        this.chatFacade = chatFacade;
        this.clock = clock;
    }

    @Override
    public void sendEmailVerificationOtp(EmailOtpMessage message) {
        try {
            emailSender.send(message.recipientEmail(),
                    template.verificationSubject(),
                    template.verificationBody(message.otp(), message.validFor()));
        } catch (EmailDeliveryException | MailException ex) {
            // accountId la UUID, khong phai du lieu dinh danh ca nhan - duoc phep log.
            // Khong log dia chi email, khong log OTP (rule 11). Khong nem lai: nguoi dung
            // da nhan phan hoi thanh cong tu request HTTP truoc do, khac phuc bang chuc
            // nang gui lai ma.
            log.error("Gui ma xac minh email that bai cho account {}: {}",
                    message.accountId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void sendPasswordResetOtp(EmailOtpMessage message) {
        try {
            emailSender.send(message.recipientEmail(),
                    template.passwordResetSubject(),
                    template.passwordResetBody(message.otp(), message.validFor()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui ma dat lai mat khau that bai cho account {}: {}",
                    message.accountId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void sendEmailChangeOldOtp(EmailOtpMessage message) {
        try {
            emailSender.send(message.recipientEmail(),
                    template.emailChangeOldOtpSubject(),
                    template.emailChangeOldOtpBody(message.otp(), message.validFor()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui ma xac minh email hien tai (doi email) that bai cho account {}: {}",
                    message.accountId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void sendEmailChangeNewOtp(EmailOtpMessage message) {
        try {
            emailSender.send(message.recipientEmail(),
                    template.emailChangeNewOtpSubject(),
                    template.emailChangeNewOtpBody(message.otp(), message.validFor()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui ma xac minh email moi (doi email) that bai cho account {}: {}",
                    message.accountId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void sendEmailChangedNotices(EmailChangedNotice notice) {
        try {
            emailSender.send(notice.oldEmail(), template.emailChangedOldNoticeSubject(),
                    template.emailChangedOldNoticeBody(maskEmail(notice.newEmail())));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui thong bao doi email (toi dia chi cu) that bai cho account {}: {}",
                    notice.accountId(), ex.getMessage(), ex);
        }
        try {
            emailSender.send(notice.newEmail(), template.emailChangedWelcomeSubject(),
                    template.emailChangedWelcomeBody());
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui thong bao doi email (toi dia chi moi) that bai cho account {}: {}",
                    notice.accountId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void notifyTaskerInvited(TaskerInviteNotice notice) {
        try {
            emailSender.send(notice.recipientEmail(), template.taskerInvitedSubject(),
                    template.taskerInvitedBody(notice.taskTitle()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui thong bao moi lam viec that bai cho account {}: {}",
                    notice.accountId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void notifyTaskApplicationCreated(TaskApplicationCreatedNotice notice) {
        record(notice.posterId(), NotificationType.TASK_APPLICATION_CREATED,
                notice.applicantName() + " vừa ứng tuyển \"" + notice.taskTitle() + "\"",
                "Xem hồ sơ ứng viên và chọn người phù hợp.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyTaskAssigned(TaskAssignedNotice notice) {
        record(notice.taskerId(), NotificationType.TASK_ASSIGNED,
                "Bạn đã được chọn cho \"" + notice.taskTitle() + "\"",
                "Xem lịch hẹn và chuẩn bị cho công việc.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyExtraCostApproved(ExtraCostApprovedNotice notice) {
        record(notice.taskerId(), NotificationType.EXTRA_COST_APPROVED, "Chi phí phát sinh đã được duyệt",
                formatVnd(notice.amount()) + " đã được chấp nhận cho \"" + notice.taskTitle() + "\".",
                notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingReportedCompleted(BookingReportedCompletedNotice notice) {
        record(notice.posterId(), NotificationType.BOOKING_REPORTED_COMPLETED,
                "\"" + notice.taskTitle() + "\" đang chờ bạn nghiệm thu",
                "Tasker đã báo hoàn thành công việc.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingTaskerStartedMoving(BookingTaskerStartedMovingNotice notice) {
        record(notice.posterId(), NotificationType.BOOKING_TASKER_MOVING,
                "Tasker đang di chuyển đến \"" + notice.taskTitle() + "\"",
                "Bạn có thể theo dõi vị trí của Tasker theo thời gian thực.", notice.taskId(),
                notice.applicationId(), false);
    }

    @Override
    public void notifyBookingTaskerArrived(BookingTaskerArrivedNotice notice) {
        record(notice.posterId(), NotificationType.BOOKING_TASKER_ARRIVED,
                "Tasker đã đến nơi làm việc \"" + notice.taskTitle() + "\"",
                "Tasker vừa báo đã đến nơi.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingCompleted(BookingCompletedNotice notice) {
        record(notice.taskerId(), NotificationType.BOOKING_COMPLETED,
                "\"" + notice.taskTitle() + "\" đã được nghiệm thu",
                "Người đăng đã xác nhận hoàn tất công việc.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyPaymentReleased(PaymentReleasedNotice notice) {
        record(notice.taskerId(), NotificationType.PAYMENT_RELEASED, "Bạn nhận được " + formatVnd(notice.amount()),
                "Đã vào ví của bạn cho \"" + notice.taskTitle() + "\".", notice.taskId(), notice.applicationId(),
                true);
    }

    @Override
    public void notifyReviewInvited(ReviewInvitedNotice notice) {
        record(notice.accountId(), NotificationType.REVIEW_INVITED, "Hãy đánh giá cho \"" + notice.taskTitle() + "\"",
                "Đánh giá mở trong 14 ngày kể từ khi bên đầu tiên gửi.", notice.taskId(), notice.applicationId(),
                false);
    }

    @Override
    public void notifyReviewReceived(ReviewReceivedNotice notice) {
        record(notice.revieweeId(), NotificationType.REVIEW_RECEIVED, notice.reviewerName() + " đã đánh giá bạn",
                "Gửi đánh giá của bạn để xem nội dung. Hai đánh giá công khai cùng lúc.", null,
                notice.applicationId(), false);
    }

    @Override
    public void notifyTaskClosed(TaskClosedNotice notice) {
        record(notice.accountId(), NotificationType.TASK_CLOSED, "\"" + notice.taskTitle() + "\" đã đóng",
                "Đánh giá của hai bên đã công khai.", notice.taskId(), null, false);
    }

    @Override
    public void notifyTaskCancelled(TaskCancelledNotice notice) {
        record(notice.taskerId(), NotificationType.TASK_CANCELLED, "\"" + notice.taskTitle() + "\" đã bị huỷ",
                "Người đăng đã huỷ công việc này.", notice.taskId(), null, false);
    }

    @Override
    public void notifyPriceProposalCreated(PriceProposalCreatedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.PRICE_PROPOSAL_CREATED,
                notice.proposerName() + " vừa đề xuất giá mới cho \"" + notice.taskTitle() + "\"",
                formatVnd(notice.amount()) + " — xem chi tiết trong khung chat.", notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyPriceProposalAccepted(PriceProposalAcceptedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.PRICE_PROPOSAL_ACCEPTED,
                notice.accepterName() + " đã đồng ý đề xuất giá của bạn",
                formatVnd(notice.amount()) + " cho \"" + notice.taskTitle() + "\".", notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyPriceProposalRejected(PriceProposalRejectedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.PRICE_PROPOSAL_REJECTED,
                notice.rejecterName() + " đã từ chối đề xuất giá của bạn",
                "Xem lại trong khung chat của \"" + notice.taskTitle() + "\".", notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyTaskApplicationWithdrawn(TaskApplicationWithdrawnNotice notice) {
        record(notice.posterId(), NotificationType.TASK_APPLICATION_WITHDRAWN,
                notice.taskerName() + " vừa rút ứng tuyển \"" + notice.taskTitle() + "\"",
                "Tasker đã rút đơn ứng tuyển này.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyTaskTimeChangedNeedsReconfirm(TaskTimeChangedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.taskerId(), notice.applicationId());
        // Khong co chatMessageId (FE dieu huong sang /tim-viec/:taskId, khong phai khung chat -
        // xem resolveTargetPath() ben FE) nen phai goi thang overload 9-param, KHONG dung
        // overload 7-param (tham so cuoi cua no la moneyRelated, se nuot nham gia tri alreadyRead).
        record(notice.taskerId(), NotificationType.TASK_TIME_CHANGED_NEEDS_RECONFIRM,
                "\"" + notice.taskTitle() + "\" vừa đổi thời gian mong muốn",
                "Xác nhận lại nếu bạn vẫn nhận việc này.", notice.taskId(),
                notice.applicationId(), null, false, alreadyRead);
    }

    @Override
    public void notifyTaskTimeReconfirmed(TaskTimeReconfirmedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.posterId(), notice.applicationId());
        // Khong co chatMessageId (xem Javadoc TaskTimeReconfirmedNotice) nen phai goi thang
        // overload 9-param, KHONG dung overload 7-param (tham so cuoi cua no la moneyRelated,
        // se nuot nham gia tri alreadyRead neu goi nham).
        record(notice.posterId(), NotificationType.TASK_TIME_RECONFIRMED,
                notice.taskerName() + " vẫn tiếp tục ứng tuyển \"" + notice.taskTitle() + "\" với giờ mới",
                "Tasker đã xác nhận lại sau khi bạn đổi thời gian mong muốn.", notice.taskId(),
                notice.applicationId(), null, false, alreadyRead);
    }

    @Override
    public void notifyTaskApplicationRejected(TaskApplicationRejectedNotice notice) {
        record(notice.taskerId(), NotificationType.TASK_APPLICATION_REJECTED,
                notice.posterName() + " đã từ chối ứng tuyển của bạn cho \"" + notice.taskTitle() + "\"",
                "Người đăng đã xem và quyết định không chọn ứng tuyển của bạn cho việc này.", notice.taskId(),
                notice.applicationId(), false);
    }

    @Override
    public void notifyTaskApplicationRejectedAuto(TaskApplicationRejectedAutoNotice notice) {
        record(notice.taskerId(), NotificationType.TASK_APPLICATION_REJECTED_AUTO,
                "\"" + notice.taskTitle() + "\" đã được giao cho người khác",
                "Người đăng đã chọn một ứng viên khác cho việc này.", notice.taskId(),
                notice.applicationId(), false);
    }

    @Override
    public void notifyTaskRejectedByAdmin(TaskRejectedByAdminNotice notice) {
        record(notice.posterId(), NotificationType.TASK_REJECTED_BY_ADMIN,
                "\"" + notice.taskTitle() + "\" bị quản trị viên từ chối",
                "Xem lý do từ chối trong chi tiết công việc.", notice.taskId(), null, false);
    }

    @Override
    public void notifyTaskApplicationRejectedByAdmin(TaskApplicationRejectedByAdminNotice notice) {
        record(notice.taskerId(), NotificationType.TASK_APPLICATION_REJECTED_BY_ADMIN,
                "\"" + notice.taskTitle() + "\" bị quản trị viên từ chối",
                "Quản trị viên đã từ chối công việc này sau khi kiểm duyệt.", notice.taskId(),
                notice.applicationId(), false);
    }

    @Override
    public void notifyRescheduleProposalCreated(RescheduleProposalCreatedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.RESCHEDULE_PROPOSAL_CREATED,
                notice.proposerName() + " vừa đề xuất đổi giờ làm cho \"" + notice.taskTitle() + "\"",
                "Xem chi tiết trong khung chat.", notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyRescheduleProposalAccepted(RescheduleProposalAcceptedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.RESCHEDULE_PROPOSAL_ACCEPTED,
                notice.accepterName() + " đã đồng ý đổi giờ làm",
                "Lịch mới cho \"" + notice.taskTitle() + "\" đã được cập nhật.", notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyRescheduleProposalRejected(RescheduleProposalRejectedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.RESCHEDULE_PROPOSAL_REJECTED,
                notice.rejecterName() + " đã từ chối đề xuất đổi giờ",
                "Xem lại trong khung chat của \"" + notice.taskTitle() + "\".", notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyKycApproved(KycApprovedNotice notice) {
        record(notice.accountId(), NotificationType.KYC_APPROVED, "Hồ sơ xác thực danh tính đã được duyệt",
                "Tài khoản của bạn đã xác thực danh tính thành công.", null, null, false);
    }

    @Override
    public void notifyKycRejected(KycRejectedNotice notice) {
        record(notice.accountId(), NotificationType.KYC_REJECTED, "Hồ sơ xác thực danh tính bị từ chối",
                "Lý do: " + truncateReason(notice.rejectionReason()) + " Bạn có thể nộp lại hồ sơ.", null, null,
                false);
    }

    @Override
    public void notifyCertificationApproved(CertificationApprovedNotice notice) {
        record(notice.accountId(), NotificationType.CERTIFICATION_APPROVED,
                "Chứng chỉ cho \"" + notice.categoryName() + "\" đã được duyệt",
                "Hồ sơ năng lực của bạn cho nhóm dịch vụ này đã được xác minh.", null, null, false);
    }

    @Override
    public void notifyCertificationRejected(CertificationRejectedNotice notice) {
        record(notice.accountId(), NotificationType.CERTIFICATION_REJECTED,
                "Chứng chỉ cho \"" + notice.categoryName() + "\" bị từ chối",
                "Lý do: " + truncateReason(notice.rejectionReason()) + " Bạn có thể nộp lại chứng chỉ.", null, null,
                false);
    }

    @Override
    public void notifyTaskerInviteReceived(TaskerInviteReceivedNotice notice) {
        record(notice.taskerId(), NotificationType.TASKER_INVITE_RECEIVED,
                "Bạn được mời làm \"" + notice.taskTitle() + "\"",
                "Xem chi tiết công việc và phản hồi lời mời.", notice.taskId(), null, false);
    }

    @Override
    public void notifyTaskerInviteAccepted(TaskerInviteAcceptedNotice notice) {
        record(notice.posterId(), NotificationType.TASKER_INVITE_ACCEPTED,
                notice.taskerName() + " đã nhận lời mời làm \"" + notice.taskTitle() + "\"",
                "Công việc đã được giao. Xem lịch hẹn và trao đổi với Tasker.", notice.taskId(),
                notice.applicationId(), false);
    }

    @Override
    public void notifyTaskerInviteDeclined(TaskerInviteDeclinedNotice notice) {
        record(notice.posterId(), NotificationType.TASKER_INVITE_DECLINED,
                notice.taskerName() + " đã từ chối lời mời làm \"" + notice.taskTitle() + "\"",
                "Bạn có thể mời Tasker khác cho công việc này.", notice.taskId(), null, false);
    }

    @Override
    public void notifyExtraCostSubmitted(ExtraCostSubmittedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.posterId(), notice.applicationId());
        // Khong co chatMessageId nen goi thang overload 9-param (xem canh bao o notifyTaskTimeReconfirmed()).
        record(notice.posterId(), NotificationType.EXTRA_COST_SUBMITTED,
                notice.taskerName() + " gửi chi phí phát sinh cho \"" + notice.taskTitle() + "\"",
                formatVnd(notice.amount()) + " đang chờ bạn duyệt.", notice.taskId(), notice.applicationId(), null,
                false, alreadyRead);
    }

    @Override
    public void notifyExtraCostRejected(ExtraCostRejectedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.taskerId(), notice.applicationId());
        record(notice.taskerId(), NotificationType.EXTRA_COST_REJECTED,
                notice.posterName() + " đã từ chối chi phí phát sinh của bạn",
                formatVnd(notice.amount()) + " cho \"" + notice.taskTitle() + "\" không được chấp nhận.",
                notice.taskId(), notice.applicationId(), null, false, alreadyRead);
    }

    @Override
    public void sendPasswordChangedNotice(PasswordChangedNotice notice) {
        try {
            emailSender.send(notice.recipientEmail(), template.passwordChangedSubject(),
                    template.passwordChangedBody());
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui canh bao doi mat khau that bai cho account {}: {}",
                    notice.accountId(), ex.getMessage(), ex);
        }
    }

    /**
     * Cat ly do tu choi do Admin nhap xuong toi da 300 ky tu truoc khi nhet vao body thong bao
     * (cot body gioi han 500 ky tu, con chua phan dau/cuoi cau co dinh) - tranh loi ghi DB khi Admin
     * viet ly do dai. Ly do trong thi dung cau chung chung thay vi de hong cau.
     */
    private static String truncateReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return "không có ghi chú.";
        }
        String trimmed = reason.strip();
        String clipped = trimmed.length() > 300 ? trimmed.substring(0, 297) + "..." : trimmed;
        return clipped.endsWith(".") ? clipped : clipped + ".";
    }

    /** Qua tai khong co chatMessageId - dung cho 11/14 loai khong gan voi 1 tin nhan chat cu the nao. */
    private void record(UUID recipientAccountId, NotificationType type, String title, String body, UUID taskId,
            UUID applicationId, boolean moneyRelated) {
        record(recipientAccountId, type, title, body, taskId, applicationId, null, moneyRelated, false);
    }

    /** Qua tai mac dinh chua doc (alreadyRead=false) - dung cho hau het caller, xem overload 9-param ben duoi. */
    private void record(UUID recipientAccountId, NotificationType type, String title, String body, UUID taskId,
            UUID applicationId, UUID chatMessageId, boolean moneyRelated) {
        record(recipientAccountId, type, title, body, taskId, applicationId, chatMessageId, moneyRelated, false);
    }

    /**
     * Dung chung cho ca 14 method ghi thong bao trong app o tren - ghi 1 dong notification_items
     * roi publish ngay qua WebSocket (xem NotificationRealtimePublisher). KHAC 6 method gui email
     * phia tren (khong bao gio nem exception, loi chi log) - day la ghi DB cung nghiep vu, loi o
     * day (vd vi pham FK) NEN duoc nem ra ngoai cho @Async executor bat va log (xem Javadoc
     * NotificationAsyncConfig), khong co ly do nao de nuot loi am tham nhu luong email. chatMessageId
     * chi khac null cho 3 loai PRICE_PROPOSAL_*. alreadyRead=true (CHI 3 loai PRICE_PROPOSAL_* truyen,
     * xem ChatFacade.isViewingChannel()) nghia la nguoi nhan dang mo san dung khung chat lien quan luc
     * su kien xay ra - ghi thong bao NGAY DA DOC (markRead ngay tai thoi diem tao) de khong lam badge
     * chuong nhay vo ly du ho da thay truc tiep trong chat, nhung van giu dong lich su trong "Tat ca".
     */
    private void record(UUID recipientAccountId, NotificationType type, String title, String body, UUID taskId,
            UUID applicationId, UUID chatMessageId, boolean moneyRelated, boolean alreadyRead) {
        Instant now = clock.instant();
        NotificationItem item = NotificationItem.create(UUID.randomUUID(), recipientAccountId, type, title, body,
                taskId, applicationId, chatMessageId, moneyRelated, now);
        if (alreadyRead) {
            item.markRead(now);
        }
        itemRepository.save(item);
        long unreadCount = itemRepository.countByRecipientAccountIdAndReadAtIsNull(recipientAccountId);
        realtimePublisher.publishNew(recipientAccountId, type, taskId, applicationId, unreadCount);
    }

    /** Dinh dang tien theo .claude/rules/22-vietnamese-copy.md - trung voi ChatSystemMessages.formatVnd() nhung khong tai su dung duoc vi method do private va khac module. */
    private static String formatVnd(long amount) {
        return String.format("%,d", amount).replace(',', '.') + " ₫";
    }

    /**
     * Rut gon email de hien trong thong bao gui toi dia chi CU (vd "new***@gmail.com") -
     * khong lo toan bo email moi cho nguoi doc (co the la thiet bi/hop thu dung chung).
     * Giu 3 ky tu dau cua phan local-part (hoac ca phan do neu ngan hon 3 ky tu), thay phan
     * con lai bang "***", giu nguyen domain.
     */
    private String maskEmail(String email) {
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return "***";
        }
        String localPart = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        String visible = localPart.length() <= 3 ? localPart : localPart.substring(0, 3);
        return visible + "***" + domain;
    }
}
