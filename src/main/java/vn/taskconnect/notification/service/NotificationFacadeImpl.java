package vn.taskconnect.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.common.time.AppTimeZone;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.NotificationType;
import vn.taskconnect.notification.api.dto.BookingCompletedNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledByPosterNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledMidJobNotice;
import vn.taskconnect.notification.api.dto.BookingCancelledNoShowNotice;
import vn.taskconnect.notification.api.dto.BookingNoShowWarningNotice;
import vn.taskconnect.notification.api.dto.EscrowPaymentExpiredNotice;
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
import vn.taskconnect.notification.api.dto.TaskClosedNotice;
import vn.taskconnect.notification.api.dto.TaskExpiredNotice;
import vn.taskconnect.notification.api.dto.TaskOverdueNotice;
import vn.taskconnect.notification.api.dto.TaskUrgentNotice;
import vn.taskconnect.notification.api.dto.TaskTimeChangedNotice;
import vn.taskconnect.notification.api.dto.TaskInviteNotice;
import vn.taskconnect.notification.api.dto.TaskTimeReconfirmedNotice;
import vn.taskconnect.notification.api.dto.TaskerViolationRecordedNotice;
import vn.taskconnect.notification.entity.NotificationItem;
import vn.taskconnect.notification.infrastructure.EmailDeliveryException;
import vn.taskconnect.notification.infrastructure.EmailOtpTemplate;
import vn.taskconnect.notification.infrastructure.EmailSender;
import vn.taskconnect.notification.infrastructure.NotificationRealtimePublisher;
import vn.taskconnect.notification.repository.NotificationItemRepository;

@Service
class NotificationFacadeImpl implements NotificationFacade {

    private static final Logger log = LoggerFactory.getLogger(NotificationFacadeImpl.class);

    /** So lan doc lai + thu gop khi UPDATE nguyen tu that bai vi tranh chap (dong bi doc/luong khac vua gop). */
    private static final int MAX_MERGE_ATTEMPTS = 3;

    /** Gio co mat trong thong bao nhac lich ("09:00"), gio Viet Nam - xem notifyBookingScheduleReminder(). */
    private static final DateTimeFormatter REMINDER_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(AppTimeZone.VIETNAM);

    /** Ngay hen kem theo ("05/11", khong nam - .claude/rules/22-vietnamese-copy.md), gio Viet Nam. */
    private static final DateTimeFormatter REMINDER_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM")
            .withZone(AppTimeZone.VIETNAM);

    /** Han nop phi nen tang kem theo ("11/11 · 18:45", .claude/rules/22-vietnamese-copy.md), gio Viet Nam - xem notifyBookingCompleted(). */
    private static final DateTimeFormatter FEE_DUE_FORMAT = DateTimeFormatter.ofPattern("dd/MM · HH:mm")
            .withZone(AppTimeZone.VIETNAM);

    private final EmailSender emailSender;
    private final EmailOtpTemplate template;
    private final NotificationItemRepository itemRepository;
    private final NotificationRealtimePublisher realtimePublisher;
    private final Clock clock;
    // Dung de ghi san DA DOC cho 3 loai PRICE_PROPOSAL_* khi nguoi nhan dang mo san kenh chat
    // lien quan - xem Javadoc ChatFacade.isViewingChannel() va 3 method notifyPriceProposal*.
    private final ChatFacade chatFacade;
    // Ghi san vai tro nguoi nhan (Poster/Tasker) vao moi dong moi - xem Javadoc RecipientRoleResolver.
    private final RecipientRoleResolver recipientRoleResolver;

    NotificationFacadeImpl(EmailSender emailSender, EmailOtpTemplate template,
            NotificationItemRepository itemRepository, NotificationRealtimePublisher realtimePublisher,
            ChatFacade chatFacade, RecipientRoleResolver recipientRoleResolver, Clock clock) {
        this.emailSender = emailSender;
        this.template = template;
        this.itemRepository = itemRepository;
        this.realtimePublisher = realtimePublisher;
        this.chatFacade = chatFacade;
        this.recipientRoleResolver = recipientRoleResolver;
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
    public void sendLoginOtp(EmailOtpMessage message) {
        try {
            emailSender.send(message.recipientEmail(),
                    template.loginOtpSubject(),
                    template.loginOtpBody(message.otp(), message.validFor()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui ma dang nhap hai lop that bai cho account {}: {}",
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

    /**
     * Loai thong bao DUY NHAT trong app gui kem email - giu lai hanh vi cua notifyTaskerInvited()
     * cu (module Matching, da xoa) vi loi moi truc tiep la viec Tasker khong he mong doi, co the
     * nhieu ngay khong mo app, va chi co 24h de phan hoi truoc khi tu het han. Dong
     * notification_items ghi TRUOC (loi o day nem ra ngoai nhu moi method record() khac), email
     * gui sau va loi chi log - mat email khong duoc lam mat thong bao trong app.
     */
    @Override
    public void notifyTaskInviteReceived(TaskInviteNotice notice) {
        record(notice.recipientId(), NotificationType.TASK_INVITE_RECEIVED,
                notice.counterpartName() + " mời bạn nhận việc \"" + notice.taskTitle() + "\"",
                "Xem chi tiết và phản hồi trước khi lời mời hết hạn.", notice.taskId(), notice.applicationId(),
                false);
        if (notice.recipientEmail() == null) {
            // Khong doc duoc tai khoan (khong nen xay ra) - dong thong bao trong app o tren da
            // ghi xong, chi bo qua phan email thay vi nem NPE vao executor @Async.
            return;
        }
        try {
            emailSender.send(notice.recipientEmail(), template.taskerInvitedSubject(),
                    template.taskerInvitedBody(notice.taskTitle()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui email thong bao moi lam viec that bai cho account {}: {}",
                    notice.recipientId(), ex.getMessage(), ex);
        }
    }

    @Override
    public void notifyTaskInviteAccepted(TaskInviteNotice notice) {
        record(notice.recipientId(), NotificationType.TASK_INVITE_ACCEPTED,
                notice.counterpartName() + " đã nhận lời mời cho \"" + notice.taskTitle() + "\"",
                "Chọn người này để giữ tiền và chốt lịch hẹn.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyTaskInviteDeclined(TaskInviteNotice notice) {
        record(notice.recipientId(), NotificationType.TASK_INVITE_DECLINED,
                notice.counterpartName() + " đã từ chối lời mời cho \"" + notice.taskTitle() + "\"",
                "Bạn có thể mời một Tasker khác cho công việc này.", notice.taskId(), notice.applicationId(),
                false);
    }

    @Override
    public void notifyTaskInviteExpired(TaskInviteNotice notice) {
        record(notice.recipientId(), NotificationType.TASK_INVITE_EXPIRED,
                "Lời mời gửi " + notice.counterpartName() + " đã hết hạn",
                "Tasker này không phản hồi. Bạn có thể mời lại hoặc mời người khác.", notice.taskId(),
                notice.applicationId(), false);
    }

    @Override
    public void notifyTaskInviteRevoked(TaskInviteNotice notice) {
        record(notice.recipientId(), NotificationType.TASK_INVITE_REVOKED,
                notice.counterpartName() + " đã thu hồi lời mời cho \"" + notice.taskTitle() + "\"",
                "Lời mời này không còn hiệu lực.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyTaskApplicationCreated(TaskApplicationCreatedNotice notice) {
        recordGrouped(notice.posterId(), NotificationType.TASK_APPLICATION_CREATED, notice.taskId(),
                notice.applicationId(),
                count -> groupedActor(notice.applicantName(), count) + " vừa ứng tuyển \"" + notice.taskTitle() + "\"",
                count -> count <= 1 ? "Xem hồ sơ ứng viên và chọn người phù hợp."
                        : "Xem danh sách ứng viên và chọn người phù hợp.",
                false);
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
                "Khoảng giá " + formatVnd(notice.minAmount()) + " - " + formatVnd(notice.maxAmount())
                        + " đã được duyệt cho \"" + notice.taskTitle() + "\". Hãy xác nhận giá thực tế trong 6 giờ.",
                notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingReportedCompleted(BookingReportedCompletedNotice notice) {
        record(notice.posterId(), NotificationType.BOOKING_REPORTED_COMPLETED,
                "\"" + notice.taskTitle() + "\" đang chờ bạn xác nhận hoàn tất",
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
        // "Dang di chuyen" het y nghia khi Tasker da den noi - danh dau da doc de khong con 2 dong cung luc.
        itemRepository.markReadByApplication(notice.posterId(), NotificationType.BOOKING_TASKER_MOVING,
                notice.applicationId(), clock.instant());
        record(notice.posterId(), NotificationType.BOOKING_TASKER_ARRIVED,
                "Tasker đã đến nơi làm việc \"" + notice.taskTitle() + "\"",
                "Tasker vừa báo đã đến nơi.", notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingCompleted(BookingCompletedNotice notice) {
        // Don tra tien mat (co nghia vu phi): nhac nop phi + danh gia, to vang. Don giu tien: chi nhac danh gia
        // (so tien nhan da co thong bao PAYMENT_RELEASED rieng). Tasker khong nhan REVIEW_INVITED rieng nua.
        boolean cash = notice.platformFeeAmount() != null && notice.platformFeeDueAt() != null;
        String body = cash
                ? "Bạn vui lòng nộp phí nền tảng " + formatVnd(notice.platformFeeAmount()) + " trước "
                        + FEE_DUE_FORMAT.format(notice.platformFeeDueAt()) + " và đánh giá người đăng."
                : "Bạn vui lòng đánh giá người đăng.";
        record(notice.taskerId(), NotificationType.BOOKING_COMPLETED,
                "Người đăng đã xác nhận hoàn tất \"" + notice.taskTitle() + "\"",
                body, notice.taskId(), notice.applicationId(), cash);
    }

    @Override
    public void notifyBookingCancelledByPoster(BookingCancelledByPosterNotice notice) {
        record(notice.taskerId(), NotificationType.BOOKING_CANCELLED_BY_POSTER,
                "\"" + notice.taskTitle() + "\" đã bị huỷ lịch hẹn",
                "Người đăng đã huỷ lịch hẹn trước giờ hẹn.", notice.taskId(), notice.applicationId(), false);
    }

    /**
     * Thong bao cho Poster biet lan chon ung vien vua roi khong thanh vi khong chuyen khoan kip han
     * giu tien. isMoney = false co y: Poster KHONG bi tru dong nao (hold ket thuc o FAILED, chua
     * bao gio co tien vao), to vang la noi sai ve tien. applicationId gui kem de FE mo dung the ung
     * vien - sau V138 Poster co the bam "Chon nguoi nay" lai chinh ung vien do.
     */
    @Override
    public void notifyEscrowPaymentExpired(EscrowPaymentExpiredNotice notice) {
        record(notice.posterId(), NotificationType.ESCROW_PAYMENT_EXPIRED,
                "Hết hạn thanh toán cho \"" + notice.taskTitle() + "\"",
                "Lịch hẹn đã bị huỷ vì chưa nhận được tiền giữ tạm. Bạn không bị trừ tiền và có thể chọn lại.",
                notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyPaymentReleased(PaymentReleasedNotice notice) {
        record(notice.taskerId(), NotificationType.PAYMENT_RELEASED, "Bạn nhận được " + formatVnd(notice.amount()),
                "Đang chuyển về tài khoản ngân hàng đã liên kết của bạn cho \"" + notice.taskTitle() + "\".",
                notice.taskId(), notice.applicationId(),
                true);
    }

    @Override
    public void notifyReviewInvited(ReviewInvitedNotice notice) {
        record(notice.accountId(), NotificationType.REVIEW_INVITED, "Hãy đánh giá cho \"" + notice.taskTitle() + "\"",
                "Đánh giá chỉ mở trong một thời hạn kể từ khi công việc hoàn tất. Hết hạn sẽ không đánh giá được nữa.",
                notice.taskId(), notice.applicationId(),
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

    /** Viec qua gio hen, dang an han: Poster nhan loi nhac doi gio/huy, Tasker dang cho chi duoc bao thong tin (giong van trung tinh, khong tao ap luc). */
    @Override
    public void notifyTaskOverdue(TaskOverdueNotice notice) {
        String title = "\"" + notice.taskTitle() + "\" đã quá giờ hẹn";
        if (notice.forPoster()) {
            record(notice.recipientAccountId(), NotificationType.TASK_OVERDUE, title,
                    "Hãy đổi giờ hẹn hoặc huỷ việc trong " + notice.graceHours()
                            + " giờ tới, nếu không việc sẽ tự đóng.",
                    notice.taskId(), null, false);
        } else {
            record(notice.recipientAccountId(), NotificationType.TASK_OVERDUE_APPLICANT, title,
                    "Người đăng chưa chọn người làm. Bạn sẽ được báo nếu họ đổi giờ hẹn hoặc việc được đóng.",
                    notice.taskId(), null, false);
        }
    }

    /** Viec tu dong het han: Poster duoc goi y dang lai, Tasker biet viec da dong (don chat chuyen chi xem). */
    @Override
    public void notifyTaskExpired(TaskExpiredNotice notice) {
        record(notice.recipientAccountId(), NotificationType.TASK_EXPIRED,
                "\"" + notice.taskTitle() + "\" đã hết hạn",
                notice.forPoster()
                        ? "Việc đã quá giờ hẹn mà chưa chọn người làm. Bạn có thể đăng lại việc này với giờ hẹn mới."
                        : "Việc đã quá giờ hẹn và đã được đóng.",
                notice.taskId(), null, false);
    }

    /** Viec gap moi phu hop nang luc: bao Tasker da bat "Nhan viec gap", giong van trung tinh (khong "gap lam", khong dau cham than). */
    @Override
    public void notifyTaskUrgent(TaskUrgentNotice notice) {
        String when = notice.scheduledAt() != null
                ? "Cần có mặt lúc " + REMINDER_TIME_FORMAT.format(notice.scheduledAt()) + " ngày "
                        + REMINDER_DATE_FORMAT.format(notice.scheduledAt()) + ". "
                : "";
        record(notice.taskerId(), NotificationType.TASK_URGENT_NEW,
                "Việc cần gấp mới: \"" + notice.taskTitle() + "\"",
                when + "Bạn đang bật \"Nhận việc gấp\" nên được báo việc này.",
                notice.taskId(), null, false);
    }

    @Override
    public void notifyPriceProposalCreated(PriceProposalCreatedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        // Thuong luong qua lai: de xuat moi thay the de xuat chua doc truoc do (cu da het hieu luc).
        recordReplacing(notice.recipientAccountId(), NotificationType.PRICE_PROPOSAL_CREATED, notice.taskId(),
                notice.applicationId(), notice.chatMessageId(),
                notice.proposerName() + " vừa đề xuất giá mới cho \"" + notice.taskTitle() + "\"",
                formatVnd(notice.amount()) + " — xem chi tiết trong khung chat.", alreadyRead);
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
        // Poster tu choi de xuat cua Tasker: Poster van co the chon Tasker theo gia goc cua cong viec
        // (khong co buoc Tasker xac nhan lai) nen phai bao ro de Tasker kip rut ung tuyen neu khong dong y.
        String body = notice.rejectedByPoster()
                ? "Người đăng giữ mức giá gốc của \"" + notice.taskTitle()
                        + "\". Nếu không đồng ý, hãy rút ứng tuyển trước khi được chọn."
                : "Xem lại trong khung chat của \"" + notice.taskTitle() + "\".";
        record(notice.recipientAccountId(), NotificationType.PRICE_PROPOSAL_REJECTED,
                notice.rejecterName() + " đã từ chối đề xuất giá của bạn",
                body, notice.taskId(),
                notice.applicationId(), notice.chatMessageId(), false, alreadyRead);
    }

    @Override
    public void notifyTaskApplicationWithdrawn(TaskApplicationWithdrawnNotice notice) {
        recordGrouped(notice.posterId(), NotificationType.TASK_APPLICATION_WITHDRAWN, notice.taskId(),
                notice.applicationId(),
                count -> groupedActor(notice.taskerName(), count) + " vừa rút ứng tuyển \"" + notice.taskTitle() + "\"",
                count -> count <= 1 ? "Tasker đã rút đơn ứng tuyển này." : "Các Tasker đã rút đơn ứng tuyển này.",
                false);
    }

    @Override
    public void notifyTaskTimeChangedNeedsReconfirm(TaskTimeChangedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.taskerId(), notice.applicationId());
        // Khong co chatMessageId (FE dieu huong sang /tim-viec/:taskId, khong phai khung chat -
        // xem resolveTargetPath() ben FE) nen phai goi thang overload 9-param, KHONG dung
        // overload 7-param (tham so cuoi cua no la moneyRelated, se nuot nham gia tri alreadyRead).
        record(notice.taskerId(), NotificationType.TASK_TIME_CHANGED_NEEDS_RECONFIRM,
                "\"" + notice.taskTitle() + "\" "
                        + (notice.timeWasNegotiable() ? "đã chốt thời gian" : "vừa đổi thời gian mong muốn"),
                "Xác nhận lại nếu bạn vẫn nhận việc này.", notice.taskId(),
                notice.applicationId(), null, false, alreadyRead);
    }

    @Override
    public void notifyTaskTimeReconfirmed(TaskTimeReconfirmedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.posterId(), notice.applicationId());
        // Khong co chatMessageId (xem Javadoc TaskTimeReconfirmedNotice) nen phai goi thang
        // overload 9-param, KHONG dung overload 7-param (tham so cuoi cua no la moneyRelated,
        // se nuot nham gia tri alreadyRead neu goi nham).
        recordGrouped(notice.posterId(), NotificationType.TASK_TIME_RECONFIRMED, notice.taskId(),
                notice.applicationId(),
                count -> groupedActor(notice.taskerName(), count) + " vẫn tiếp tục ứng tuyển \"" + notice.taskTitle()
                        + "\" với giờ mới",
                count -> count <= 1 ? "Tasker đã xác nhận lại sau khi bạn đổi thời gian mong muốn."
                        : "Các Tasker đã xác nhận lại sau khi bạn đổi thời gian mong muốn.",
                alreadyRead);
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
    public void notifyRescheduleProposalCreated(RescheduleProposalCreatedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        recordReplacing(notice.recipientAccountId(), NotificationType.RESCHEDULE_PROPOSAL_CREATED, notice.taskId(),
                notice.applicationId(), notice.chatMessageId(),
                notice.proposerName() + " vừa đề xuất đổi giờ làm cho \"" + notice.taskTitle() + "\"",
                "Xem chi tiết trong khung chat.", alreadyRead);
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
    public void notifyRescheduleProposalExpired(RescheduleProposalExpiredNotice notice) {
        // Ben con lai khong duoc bao them: chi danh dau da doc thong bao "de xuat doi gio" cu cua ho (bam vao van mo dung khung chat).
        itemRepository.markReadByApplication(notice.otherPartyAccountId(), NotificationType.RESCHEDULE_PROPOSAL_CREATED,
                notice.applicationId(), clock.instant());
        boolean alreadyRead = chatFacade.isViewingChannel(notice.recipientAccountId(), notice.applicationId());
        record(notice.recipientAccountId(), NotificationType.RESCHEDULE_PROPOSAL_EXPIRED,
                "Đề xuất đổi giờ cho \"" + notice.taskTitle() + "\" đã hết hạn",
                "Lịch hẹn vẫn giữ như cũ. Xem lại trong khung chat.", notice.taskId(), notice.applicationId(),
                notice.chatMessageId(), false, alreadyRead);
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
    public void notifyExtraCostSubmitted(ExtraCostSubmittedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.posterId(), notice.applicationId());
        // Khong co chatMessageId nen goi thang overload 9-param (xem canh bao o notifyTaskTimeReconfirmed()).
        // Moi don chi co toi da 1 batch PENDING nen khoan gui lai (sau khi thu hoi/duyet/tu choi) THAY
        // thong bao chua doc cu bang so tien moi nhat, khong dem "N khoan".
        recordReplacing(notice.posterId(), NotificationType.EXTRA_COST_SUBMITTED, notice.taskId(),
                notice.applicationId(), null,
                notice.taskerName() + " gửi chi phí phát sinh cho \"" + notice.taskTitle() + "\"",
                formatVnd(notice.amount()) + " đang chờ bạn duyệt.", alreadyRead);
    }

    @Override
    public void notifyExtraCostRejected(ExtraCostRejectedNotice notice) {
        boolean alreadyRead = chatFacade.isViewingChannel(notice.taskerId(), notice.applicationId());
        record(notice.taskerId(), NotificationType.EXTRA_COST_REJECTED,
                notice.posterName() + " đã từ chối chi phí phát sinh của bạn",
                formatVnd(notice.amount()) + " cho \"" + notice.taskTitle() + "\" không được chấp nhận.",
                notice.taskId(), notice.applicationId(), null, false, alreadyRead);
    }

    /**
     * Nhac lich ngay mai cho ca 2 ben (2026-11-04). Gio hien thi la gio Tasker CO MAT, theo gio Viet Nam
     * (AppTimeZone) - khong theo mui gio JVM. Tasker nhan them dia chi va loi nhac tinh thoi gian di chuyen
     * (quyet dinh nguoi dung: gio hen la gio co mat, khong phai gio xuat phat).
     */
    @Override
    public void notifyBookingScheduleReminder(BookingScheduleReminderNotice notice) {
        String when = REMINDER_TIME_FORMAT.format(notice.scheduledAt()) + " ngày mai ("
                + REMINDER_DATE_FORMAT.format(notice.scheduledAt()) + ")";
        String place = notice.addressText() == null || notice.addressText().isBlank()
                ? "" : " tại " + notice.addressText();
        record(notice.taskerId(), NotificationType.BOOKING_SCHEDULE_REMINDER,
                "Nhắc lịch: có mặt lúc " + when,
                "\"" + notice.taskTitle() + "\"" + place + ". Nhớ tính thời gian di chuyển để đến đúng giờ.",
                notice.taskId(), notice.applicationId(), false);
        record(notice.posterId(), NotificationType.BOOKING_SCHEDULE_REMINDER,
                "Nhắc lịch: " + notice.taskerName() + " sẽ có mặt lúc " + when,
                "Cho việc \"" + notice.taskTitle() + "\". Hãy sắp xếp để có người ở nơi làm việc đón Tasker.",
                notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyComplaintFiled(ComplaintFiledNotice notice) {
        recordComplaint(notice.taskerId(), NotificationType.COMPLAINT_FILED, NotificationRecipientRole.TASKER,
                "Có khiếu nại mới cho một công việc đã hoàn tất",
                "Người đăng đã mở khiếu nại. Vào xem chi tiết và phản hồi.", notice.complaintId(), false);
    }

    @Override
    public void notifyComplaintProposalReceived(ComplaintProposalReceivedNotice notice) {
        String body = notice.isRedoOffer()
                ? notice.senderName() + " đề xuất làm lại, không hoàn tiền."
                : notice.senderName() + " đề xuất hoàn " + formatVnd(notice.amount()) + ".";
        recordComplaint(notice.recipientAccountId(), NotificationType.COMPLAINT_PROPOSAL_RECEIVED,
                notice.recipientRole(), "Có đề xuất thương lượng mới", body, notice.complaintId(),
                !notice.isRedoOffer());
    }

    @Override
    public void notifyComplaintProposalRejected(ComplaintProposalRejectedNotice notice) {
        recordComplaint(notice.recipientAccountId(), NotificationType.COMPLAINT_PROPOSAL_REJECTED,
                notice.recipientRole(), notice.rejecterName() + " đã từ chối đề xuất thương lượng",
                "Bạn có thể gửi một đề xuất khác hoặc yêu cầu Admin phân xử.", notice.complaintId(), false);
    }

    @Override
    public void notifyComplaintVerdictGiven(ComplaintVerdictGivenNotice notice) {
        boolean isPoster = notice.recipientRole() == NotificationRecipientRole.POSTER;
        String body = switch (notice.verdictType()) {
            case "REFUND_POSTER" -> isPoster
                    ? "Bạn được hoàn " + formatVnd(notice.refundAmount()) + "."
                    : "Bạn cần hoàn " + formatVnd(notice.refundAmount()) + " cho người đăng.";
            case "REQUIRE_REDO" -> isPoster
                    ? "Admin yêu cầu Tasker làm lại theo các hạng mục đã nêu."
                    : "Bạn cần làm lại theo các hạng mục Admin đã yêu cầu.";
            default -> "Khiếu nại đã bị từ chối.";
        };
        recordComplaint(notice.recipientAccountId(), NotificationType.COMPLAINT_VERDICT_GIVEN,
                notice.recipientRole(), "Admin đã ra kết luận khiếu nại", body, notice.complaintId(),
                "REFUND_POSTER".equals(notice.verdictType()));
    }

    @Override
    public void notifyBookingNoShowWarning(BookingNoShowWarningNotice notice) {
        record(notice.taskerId(), NotificationType.BOOKING_NO_SHOW_WARNING,
                "Bạn chưa báo đã đến nơi cho \"" + notice.taskTitle() + "\"",
                "Đã quá giờ hẹn. Hãy bấm \"Tôi đã đến nơi\" ngay khi có mặt để tránh bị huỷ lịch hẹn.",
                notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingCancelledNoShow(BookingCancelledNoShowNotice notice) {
        record(notice.posterId(), NotificationType.BOOKING_CANCELLED_NO_SHOW,
                "\"" + notice.taskTitle() + "\" đã bị huỷ vì Tasker không đến",
                "Tasker không đến đúng giờ hẹn. Lịch hẹn đã được huỷ và tiền đã được xử lý hoàn trả theo phương thức thanh toán.",
                notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyTaskerViolationRecorded(TaskerViolationRecordedNotice notice) {
        String body = notice.sanctioned()
                ? "Đây là vi phạm thứ 2 trở lên trong vòng 1 tháng gần đây. Tài khoản bị khoá nhận việc mới đến "
                        + FEE_DUE_FORMAT.format(notice.sanctionedUntil()) + "."
                : "Đây là lần đầu tiên. Lần vi phạm tiếp theo trong vòng 1 tháng tới sẽ bị khoá nhận việc mới 3 ngày.";
        record(notice.taskerId(), NotificationType.TASKER_VIOLATION_RECORDED,
                "Bạn vừa bị ghi nhận 1 vi phạm cho \"" + notice.taskTitle() + "\"",
                body, notice.taskId(), notice.applicationId(), false);
    }

    @Override
    public void notifyBookingCancelledMidJob(BookingCancelledMidJobNotice notice) {
        record(notice.posterId(), NotificationType.BOOKING_CANCELLED_MID_JOB,
                "\"" + notice.taskTitle() + "\" đã bị Tasker huỷ giữa chừng",
                "Tasker đã tự huỷ lịch hẹn khi đang thực hiện công việc. Tiền đã được xử lý hoàn trả theo phương thức thanh toán.",
                notice.taskId(), notice.applicationId(), false);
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

    @Override
    public void sendNewDeviceLoginNotice(NewDeviceLoginNotice notice) {
        try {
            emailSender.send(notice.recipientEmail(), template.newDeviceLoginSubject(),
                    template.newDeviceLoginBody(notice.deviceLabel(), notice.ipAddress(), notice.loggedInAt()));
        } catch (EmailDeliveryException | MailException ex) {
            log.error("Gui canh bao dang nhap la that bai cho account {}: {}",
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

    /** Ten nguoi gui + "va N nguoi khac" khi da gop (count > 1), vd "Khanh Gia va 2 nguoi khac". */
    private static String groupedActor(String name, int count) {
        return count <= 1 ? name : name + " và " + (count - 1) + " người khác";
    }

    /**
     * Ghi thong bao "nhieu nguoi cung lam 1 viec voi cung 1 task" (ung tuyen moi, rut ung tuyen, xac nhan
     * lai gio moi, tu choi loi moi): neu nguoi nhan con 1 dong CHUA DOC cung loai + task thi GOP su kien
     * nay vao do (groupCount + 1, title "A va N nguoi khac ..."), nguoc lai tao dong moi. Sau khi gop dong
     * khong con tro toi 1 don cu the (applicationId = null) de bam vao se mo ca danh sach ung vien. Dong da
     * doc khong bao gio bi gop; alreadyRead = true (dang mo san khung chat) cung bo qua gop va ghi thang dong da doc.
     */
    private void recordGrouped(UUID recipientAccountId, NotificationType type, UUID taskId, UUID applicationId,
            IntFunction<String> titleByCount, IntFunction<String> bodyByCount, boolean alreadyRead) {
        if (!alreadyRead) {
            for (int attempt = 0; attempt < MAX_MERGE_ATTEMPTS; attempt++) {
                Optional<NotificationItem> open = itemRepository
                        .findFirstByRecipientAccountIdAndTypeAndTaskIdAndReadAtIsNullOrderByCreatedAtDesc(
                                recipientAccountId, type, taskId);
                if (open.isEmpty()) {
                    break;
                }
                NotificationItem existing = open.get();
                int newCount = existing.getGroupCount() + 1;
                int updated = itemRepository.mergeIfStillUnread(existing.getId(), existing.getGroupCount(), newCount,
                        titleByCount.apply(newCount), bodyByCount.apply(newCount), null, existing.getChatMessageId(),
                        clock.instant());
                if (updated == 1) {
                    publishMerged(recipientAccountId, type, taskId, applicationId);
                    return;
                }
                // 0 dong: dong vua bi doc hoac luong khac vua gop - doc lai roi thu tiep.
            }
        }
        record(recipientAccountId, type, titleByCount.apply(1), bodyByCount.apply(1), taskId, applicationId, null,
                false, alreadyRead);
    }

    /**
     * Ghi thong bao "cung 1 nguoi gui lai nhieu lan tren cung 1 don" (de xuat gia, de xuat doi gio, chi phi
     * phat sinh): neu nguoi nhan con 1 dong CHUA DOC cung loai + don thi THAY noi dung bang ban moi nhat
     * (ban cu da het hieu luc), giu groupCount. alreadyRead = true (dang mo san khung chat) thi danh dau
     * da doc cac dong chua doc cu cung loai + don roi ghi dong moi o trang thai da doc.
     */
    private void recordReplacing(UUID recipientAccountId, NotificationType type, UUID taskId, UUID applicationId,
            UUID chatMessageId, String title, String body, boolean alreadyRead) {
        if (alreadyRead) {
            itemRepository.markReadByApplication(recipientAccountId, type, applicationId, clock.instant());
        } else {
            for (int attempt = 0; attempt < MAX_MERGE_ATTEMPTS; attempt++) {
                Optional<NotificationItem> open = itemRepository
                        .findFirstByRecipientAccountIdAndTypeAndApplicationIdAndReadAtIsNullOrderByCreatedAtDesc(
                                recipientAccountId, type, applicationId);
                if (open.isEmpty()) {
                    break;
                }
                NotificationItem existing = open.get();
                int updated = itemRepository.mergeIfStillUnread(existing.getId(), existing.getGroupCount(),
                        existing.getGroupCount(), title, body, applicationId, chatMessageId, clock.instant());
                if (updated == 1) {
                    publishMerged(recipientAccountId, type, taskId, applicationId);
                    return;
                }
            }
        }
        record(recipientAccountId, type, title, body, taskId, applicationId, chatMessageId, false, alreadyRead);
    }

    /** Publish realtime sau khi gop/thay 1 dong - so chua doc khong doi nhung FE can nap lai danh sach va man hinh dang mo. */
    private void publishMerged(UUID recipientAccountId, NotificationType type, UUID taskId, UUID applicationId) {
        long unreadCount = itemRepository.countByRecipientAccountIdAndReadAtIsNull(recipientAccountId);
        realtimePublisher.publishNew(recipientAccountId, type, taskId, applicationId, unreadCount);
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
        NotificationItem item = NotificationItem.create(UUID.randomUUID(), recipientAccountId, type,
                recipientRoleResolver.resolve(type, recipientAccountId, taskId, applicationId), title, body,
                taskId, applicationId, chatMessageId, moneyRelated, now);
        if (alreadyRead) {
            item.markRead(now);
        }
        itemRepository.save(item);
        long unreadCount = itemRepository.countByRecipientAccountIdAndReadAtIsNull(recipientAccountId);
        realtimePublisher.publishNew(recipientAccountId, type, taskId, applicationId, unreadCount);
    }

    /**
     * Dung cho 4 loai COMPLAINT_* - khac 3 overload record() ben tren vi recipientRole luon biet
     * CHAC CHAN ngay tai noi goi (Complaint chi co dung 2 phia la Poster/Tasker cua chinh no, khong
     * can RecipientRoleResolver tra cuu qua TaskFacade nhu cac loai khac), va gan voi complaintId
     * thay vi taskId/applicationId/chatMessageId (ca 3 deu null) - xem Javadoc truong
     * NotificationItem.complaintId.
     */
    private void recordComplaint(UUID recipientAccountId, NotificationType type,
            NotificationRecipientRole recipientRole, String title, String body, UUID complaintId,
            boolean moneyRelated) {
        Instant now = clock.instant();
        NotificationItem item = NotificationItem.create(UUID.randomUUID(), recipientAccountId, type, recipientRole,
                title, body, null, null, null, complaintId, moneyRelated, now);
        itemRepository.save(item);
        long unreadCount = itemRepository.countByRecipientAccountIdAndReadAtIsNull(recipientAccountId);
        realtimePublisher.publishNew(recipientAccountId, type, null, null, unreadCount);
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
