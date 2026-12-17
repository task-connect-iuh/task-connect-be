package vn.taskconnect.admin.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.admin.api.dto.SystemParameterChangeSummary;
import vn.taskconnect.admin.api.dto.SystemParameterSummary;
import vn.taskconnect.admin.entity.AdminSystemParameter;
import vn.taskconnect.admin.entity.SystemParameter;
import vn.taskconnect.admin.entity.SystemParameterChange;
import vn.taskconnect.admin.repository.AdminSystemParameterRepository;
import vn.taskconnect.admin.repository.SystemParameterChangeRepository;
import vn.taskconnect.admin.repository.SystemParameterRepository;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.auth.api.dto.AccountSummary;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.common.response.PageResponse;

/** Trien khai duy nhat cua AdminFacade - khong module nao khac trong admin duoc implements interface nay. */
@Service
class AdminFacadeImpl implements AdminFacade {

    private static final String KEY_MAX_CONCURRENT_INVITES_PER_TASK = "max_concurrent_invites_per_task";
    private static final String KEY_INVITE_EXPIRY_HOURS = "invite_expiry_hours";
    private static final String KEY_CHAT_MESSAGE_RECALL_WINDOW_MINUTES = "chat_message_recall_window_minutes";
    private static final String KEY_CHAT_MAX_PINNED_MESSAGES_PER_CHANNEL = "chat_max_pinned_messages_per_channel";
    private static final String KEY_CHAT_IMAGE_MAX_COUNT_PER_MESSAGE = "chat_image_max_count_per_message";
    private static final String KEY_CHAT_IMAGE_MAX_SIZE_MB = "chat_image_max_size_mb";
    private static final String KEY_CHAT_VIDEO_MAX_COUNT_PER_MESSAGE = "chat_video_max_count_per_message";
    private static final String KEY_CHAT_VIDEO_MAX_SIZE_MB = "chat_video_max_size_mb";
    private static final String KEY_CHAT_VIDEO_MAX_DURATION_SECONDS = "chat_video_max_duration_seconds";
    private static final String KEY_CHAT_FILE_MAX_COUNT_PER_MESSAGE = "chat_file_max_count_per_message";
    private static final String KEY_CHAT_FILE_MAX_SIZE_MB = "chat_file_max_size_mb";
    private static final String KEY_CHAT_VOICE_MAX_DURATION_SECONDS = "chat_voice_max_duration_seconds";
    private static final String KEY_CHAT_VOICE_MAX_SIZE_MB = "chat_voice_max_size_mb";
    private static final String KEY_ESCROW_PAYMENT_TIMEOUT_MINUTES = "escrow_payment_timeout_minutes";
    private static final String KEY_COMPLAINT_ARBITRATION_SLA_HOURS = "complaint_arbitration_sla_hours";
    private static final String KEY_BOOKING_REMINDER_HOUR_OF_DAY = "booking_reminder_hour_of_day";
    private static final String KEY_BOOKING_CONFLICT_WINDOW_MINUTES = "booking_conflict_window_minutes";
    private static final String KEY_REVIEW_WINDOW_DAYS = "review_window_days";
    private static final String KEY_TASK_MIN_LEAD_MINUTES = "task_min_lead_minutes";
    private static final String KEY_TASK_EXPIRY_GRACE_HOURS = "task_expiry_grace_hours";
    private static final String KEY_RESCHEDULE_PROPOSAL_EXPIRY_LEAD_MINUTES = "reschedule_proposal_expiry_lead_minutes";
    private static final String KEY_BOOKING_START_MOVING_LEAD_MINUTES = "booking_start_moving_lead_minutes";
    private static final String KEY_CALL_RING_TIMEOUT_SECONDS = "call_ring_timeout_seconds";
    private static final String KEY_CALL_RING_ACK_TIMEOUT_SECONDS = "call_ring_ack_timeout_seconds";
    private static final String KEY_TASK_URGENT_WINDOW_HOURS = "task_urgent_window_hours";
    private static final String KEY_BOOKING_AUTO_CONFIRM_WINDOW_HOURS = "booking_auto_confirm_window_hours";
    private static final String KEY_TASK_URGENT_MAX_RECIPIENTS = "task_urgent_max_recipients";
    private static final String KEY_BOOKING_NO_SHOW_WARNING_MINUTES = "booking_no_show_warning_minutes";
    private static final String KEY_BOOKING_NO_SHOW_CANCEL_HOURS = "booking_no_show_cancel_hours";

    private final AdminSystemParameterRepository repository;
    private final SystemParameterRepository systemParameterRepository;
    private final SystemParameterChangeRepository systemParameterChangeRepository;
    private final AuthFacade authFacade;

    AdminFacadeImpl(AdminSystemParameterRepository repository, SystemParameterRepository systemParameterRepository,
            SystemParameterChangeRepository systemParameterChangeRepository, AuthFacade authFacade) {
        this.repository = repository;
        this.systemParameterRepository = systemParameterRepository;
        this.systemParameterChangeRepository = systemParameterChangeRepository;
        this.authFacade = authFacade;
    }

    /** Doc "platform_fee_rate" tu system_parameters (man Admin chinh duoc, xem muc 2.2 cua handoff). */
    @Override
    public BigDecimal getPlatformFeeRate() {
        return requireSystemParameter(SystemParameterKey.PLATFORM_FEE_RATE.key()).getValue();
    }

    /** Doc va parse "max_concurrent_invites_per_task" thanh so nguyen. */
    @Override
    public int getMaxConcurrentInvitesPerTask() {
        return Integer.parseInt(requireParam(KEY_MAX_CONCURRENT_INVITES_PER_TASK));
    }

    /** Doc va parse "invite_expiry_hours" thanh so nguyen dai. */
    @Override
    public long getInviteExpiryHours() {
        return Long.parseLong(requireParam(KEY_INVITE_EXPIRY_HOURS));
    }

    /** Doc va parse "chat_message_recall_window_minutes" thanh so nguyen dai. */
    @Override
    public long getChatMessageRecallWindowMinutes() {
        return Long.parseLong(requireParam(KEY_CHAT_MESSAGE_RECALL_WINDOW_MINUTES));
    }

    /** Doc va parse "chat_max_pinned_messages_per_channel" thanh so nguyen. */
    @Override
    public int getChatMaxPinnedMessagesPerChannel() {
        return Integer.parseInt(requireParam(KEY_CHAT_MAX_PINNED_MESSAGES_PER_CHANNEL));
    }

    /** Doc va parse "chat_image_max_count_per_message" thanh so nguyen. */
    @Override
    public int getChatImageMaxCountPerMessage() {
        return Integer.parseInt(requireParam(KEY_CHAT_IMAGE_MAX_COUNT_PER_MESSAGE));
    }

    /** Doc va parse "chat_image_max_size_mb" thanh so nguyen dai. */
    @Override
    public long getChatImageMaxSizeMb() {
        return Long.parseLong(requireParam(KEY_CHAT_IMAGE_MAX_SIZE_MB));
    }

    /** Doc va parse "chat_video_max_count_per_message" thanh so nguyen. */
    @Override
    public int getChatVideoMaxCountPerMessage() {
        return Integer.parseInt(requireParam(KEY_CHAT_VIDEO_MAX_COUNT_PER_MESSAGE));
    }

    /** Doc va parse "chat_video_max_size_mb" thanh so nguyen dai. */
    @Override
    public long getChatVideoMaxSizeMb() {
        return Long.parseLong(requireParam(KEY_CHAT_VIDEO_MAX_SIZE_MB));
    }

    /** Doc va parse "chat_video_max_duration_seconds" thanh so nguyen dai. */
    @Override
    public long getChatVideoMaxDurationSeconds() {
        return Long.parseLong(requireParam(KEY_CHAT_VIDEO_MAX_DURATION_SECONDS));
    }

    /** Doc va parse "chat_file_max_count_per_message" thanh so nguyen. */
    @Override
    public int getChatFileMaxCountPerMessage() {
        return Integer.parseInt(requireParam(KEY_CHAT_FILE_MAX_COUNT_PER_MESSAGE));
    }

    /** Doc va parse "chat_file_max_size_mb" thanh so nguyen dai. */
    @Override
    public long getChatFileMaxSizeMb() {
        return Long.parseLong(requireParam(KEY_CHAT_FILE_MAX_SIZE_MB));
    }

    /** Doc va parse "chat_voice_max_duration_seconds" thanh so nguyen dai. */
    @Override
    public long getChatVoiceMaxDurationSeconds() {
        return Long.parseLong(requireParam(KEY_CHAT_VOICE_MAX_DURATION_SECONDS));
    }

    /** Doc va parse "chat_voice_max_size_mb" thanh so nguyen dai. */
    @Override
    public long getChatVoiceMaxSizeMb() {
        return Long.parseLong(requireParam(KEY_CHAT_VOICE_MAX_SIZE_MB));
    }

    /** Doc va parse "escrow_payment_timeout_minutes" thanh so nguyen dai. */
    @Override
    public long getEscrowPaymentTimeoutMinutes() {
        return Long.parseLong(requireParam(KEY_ESCROW_PAYMENT_TIMEOUT_MINUTES));
    }

    /** Doc "complaint_window_hours" tu system_parameters. */
    @Override
    public long getComplaintWindowHours() {
        return requireSystemParameter(SystemParameterKey.COMPLAINT_WINDOW_HOURS.key()).getValue().longValueExact();
    }

    /**
     * Doc "booking_auto_confirm_window_hours" (V150, 2026-11-28) - so gio toi da cho Poster xac
     * nhan hoan tat truoc khi BookingAutoConfirmJob tu dong xac nhan thay.
     */
    @Override
    public long getBookingAutoConfirmWindowHours() {
        long hours = Long.parseLong(requireParam(KEY_BOOKING_AUTO_CONFIRM_WINDOW_HOURS));
        if (hours <= 0) {
            throw new IllegalStateException("Tham so " + KEY_BOOKING_AUTO_CONFIRM_WINDOW_HOURS + " phai > 0: " + hours);
        }
        return hours;
    }

    /** Doc "complaint_negotiation_hours" tu system_parameters. */
    @Override
    public long getComplaintNegotiationHours() {
        return requireSystemParameter(SystemParameterKey.COMPLAINT_NEGOTIATION_HOURS.key()).getValue().longValueExact();
    }

    /** Doc va parse "complaint_arbitration_sla_hours" thanh so nguyen dai - CHUA chuyen qua system_parameters (chua co job enforce, xem handoff muc 1). */
    @Override
    public long getComplaintArbitrationSlaHours() {
        return Long.parseLong(requireParam(KEY_COMPLAINT_ARBITRATION_SLA_HOURS));
    }

    /** Doc "refund_obligation_payment_deadline_days" tu system_parameters. */
    @Override
    public long getRefundObligationPaymentDeadlineDays() {
        return requireSystemParameter(SystemParameterKey.REFUND_OBLIGATION_PAYMENT_DEADLINE_DAYS.key())
                .getValue().longValueExact();
    }

    /** Doc "rework_deadline_default_days" tu system_parameters. */
    @Override
    public int getReworkDeadlineDefaultDays() {
        return requireSystemParameter(SystemParameterKey.REWORK_DEADLINE_DEFAULT_DAYS.key())
                .getValue().intValueExact();
    }

    /** Doc "booking_cancellation_window_hours" tu system_parameters. */
    @Override
    public long getBookingCancellationWindowHours() {
        return requireSystemParameter(SystemParameterKey.BOOKING_CANCELLATION_WINDOW_HOURS.key())
                .getValue().longValueExact();
    }

    @Override
    public List<SystemParameterSummary> listSystemParameters() {
        return systemParameterRepository.findAllByOrderByParamKeyAsc().stream().map(this::toSummary).toList();
    }

    @Override
    public SystemParameterSummary getSystemParameter(String key) {
        return toSummary(requireSystemParameter(key));
    }

    @Override
    public PageResponse<SystemParameterChangeSummary> listSystemParameterChanges(String key, Pageable pageable) {
        requireSystemParameter(key);
        Page<SystemParameterChange> page = systemParameterChangeRepository.findByParamKeyOrderByChangedAtDesc(key, pageable);
        return PageResponse.from(page, this::toChangeSummary);
    }

    @Override
    @Transactional
    public SystemParameterSummary updateSystemParameter(String key, BigDecimal newValue, String reason,
            long expectedVersion, UUID updatedBy) {
        SystemParameterKey definition = SystemParameterKey.fromKey(key)
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSPARAM_NOT_FOUND));
        SystemParameter parameter = requireSystemParameter(key);

        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new BusinessException(ErrorCode.SYSPARAM_REASON_REQUIRED);
        }
        if (parameter.getVersion() != expectedVersion) {
            throw new BusinessException(ErrorCode.SYSPARAM_VERSION_CONFLICT);
        }
        if (newValue == null || newValue.compareTo(definition.minValue()) < 0
                || newValue.compareTo(definition.maxValue()) > 0) {
            throw new BusinessException(ErrorCode.SYSPARAM_OUT_OF_RANGE,
                    "Giá trị phải trong khoảng " + definition.minValue() + " – " + definition.maxValue() + ".");
        }
        if (newValue.stripTrailingZeros().scale() > definition.maxScale()) {
            throw new BusinessException(ErrorCode.SYSPARAM_INVALID_STEP);
        }
        BigDecimal oldValue = parameter.getValue();
        if (newValue.compareTo(oldValue) == 0) {
            throw new BusinessException(ErrorCode.SYSPARAM_UNCHANGED);
        }

        Instant now = Instant.now();
        parameter.applyNewValue(newValue, updatedBy, now);
        systemParameterRepository.save(parameter);
        systemParameterChangeRepository.save(
                SystemParameterChange.record(UUID.randomUUID(), key, oldValue, newValue, reason, updatedBy, now));

        return toSummary(parameter);
    }

    private SystemParameterSummary toSummary(SystemParameter parameter) {
        String updatedByEmail = resolveEmail(parameter.getUpdatedBy());
        return new SystemParameterSummary(parameter.getParamKey(), parameter.getValueType(), parameter.getValue(),
                parameter.getDefaultValue(), parameter.getMinValue(), parameter.getMaxValue(), parameter.getVersion(),
                parameter.getUpdatedAt(), updatedByEmail);
    }

    private SystemParameterChangeSummary toChangeSummary(SystemParameterChange change) {
        return new SystemParameterChangeSummary(change.getId(), change.getOldValue(), change.getNewValue(),
                change.getReason(), resolveEmail(change.getChangedBy()), change.getChangedAt());
    }

    private String resolveEmail(UUID accountId) {
        if (accountId == null) {
            return null;
        }
        return authFacade.findAccount(accountId).map(AccountSummary::email).orElse(null);
    }

    private SystemParameter requireSystemParameter(String key) {
        return systemParameterRepository.findByParamKey(key)
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSPARAM_NOT_FOUND));
    }

    /**
     * Doc va parse "booking_reminder_hour_of_day" thanh so nguyen - nem IllegalStateException neu nam
     * ngoai 0-23 (gia tri hong lam LocalTime.of() vo trong job, bao loi cau hinh ro rang hon).
     */
    @Override
    public int getBookingReminderHourOfDay() {
        int hour = Integer.parseInt(requireParam(KEY_BOOKING_REMINDER_HOUR_OF_DAY));
        if (hour < 0 || hour > 23) {
            throw new IllegalStateException("Tham so " + KEY_BOOKING_REMINDER_HOUR_OF_DAY + " phai trong 0-23: " + hour);
        }
        return hour;
    }

    /** Doc va parse "booking_conflict_window_minutes" thanh so phut - nem IllegalStateException neu khong duong (cua so 0 se vo hieu hoa viec kiem tra trung gio mot cach am tham). */
    @Override
    public long getBookingConflictWindowMinutes() {
        long minutes = Long.parseLong(requireParam(KEY_BOOKING_CONFLICT_WINDOW_MINUTES));
        if (minutes <= 0) {
            throw new IllegalStateException("Tham so " + KEY_BOOKING_CONFLICT_WINDOW_MINUTES + " phai > 0: " + minutes);
        }
        return minutes;
    }

    /** Doc va parse "task_min_lead_minutes" thanh so phut - nem IllegalStateException neu am (0 = tat rang buoc, cho phep). */
    @Override
    public long getTaskMinLeadMinutes() {
        long minutes = Long.parseLong(requireParam(KEY_TASK_MIN_LEAD_MINUTES));
        if (minutes < 0) {
            throw new IllegalStateException("Tham so " + KEY_TASK_MIN_LEAD_MINUTES + " khong duoc am: " + minutes);
        }
        return minutes;
    }

    /** Doc va parse "task_expiry_grace_hours" thanh so gio - nem IllegalStateException neu am (0 = het han ngay khi qua gio). */
    @Override
    public long getTaskExpiryGraceHours() {
        long hours = Long.parseLong(requireParam(KEY_TASK_EXPIRY_GRACE_HOURS));
        if (hours < 0) {
            throw new IllegalStateException("Tham so " + KEY_TASK_EXPIRY_GRACE_HOURS + " khong duoc am: " + hours);
        }
        return hours;
    }

    /** Doc va parse "reschedule_proposal_expiry_lead_minutes" thanh so phut - nem IllegalStateException neu am (0 = chi het han dung luc den gio hen). */
    @Override
    public long getRescheduleProposalExpiryLeadMinutes() {
        long minutes = Long.parseLong(requireParam(KEY_RESCHEDULE_PROPOSAL_EXPIRY_LEAD_MINUTES));
        if (minutes < 0) {
            throw new IllegalStateException("Tham so " + KEY_RESCHEDULE_PROPOSAL_EXPIRY_LEAD_MINUTES + " khong duoc am: " + minutes);
        }
        return minutes;
    }

    /** Doc va parse "booking_start_moving_lead_minutes" thanh so phut - nem IllegalStateException neu am (0 = chi mo khoa dung luc den gio hen). */
    @Override
    public long getBookingStartMovingLeadMinutes() {
        long minutes = Long.parseLong(requireParam(KEY_BOOKING_START_MOVING_LEAD_MINUTES));
        if (minutes < 0) {
            throw new IllegalStateException("Tham so " + KEY_BOOKING_START_MOVING_LEAD_MINUTES + " khong duoc am: " + minutes);
        }
        return minutes;
    }

    /** Doc va parse "call_ring_timeout_seconds" thanh so giay - nem IllegalStateException neu khong duong (0 giay se lam moi cuoc goi nho ngay lap tuc). */
    @Override
    public long getCallRingTimeoutSeconds() {
        long seconds = Long.parseLong(requireParam(KEY_CALL_RING_TIMEOUT_SECONDS));
        if (seconds <= 0) {
            throw new IllegalStateException("Tham so " + KEY_CALL_RING_TIMEOUT_SECONDS + " phai > 0: " + seconds);
        }
        return seconds;
    }

    /** Doc va parse "call_ring_ack_timeout_seconds" thanh so giay - nem IllegalStateException neu khong duong (0 giay se bao moi cuoc goi la khong lien lac duoc). */
    @Override
    public long getCallRingAckTimeoutSeconds() {
        long seconds = Long.parseLong(requireParam(KEY_CALL_RING_ACK_TIMEOUT_SECONDS));
        if (seconds <= 0) {
            throw new IllegalStateException("Tham so " + KEY_CALL_RING_ACK_TIMEOUT_SECONDS + " phai > 0: " + seconds);
        }
        return seconds;
    }

    /** Doc va parse "task_urgent_window_hours" thanh so gio - nem IllegalStateException neu am (0 = chi viec hen trong cung ngay moi gap). */
    @Override
    public long getTaskUrgentWindowHours() {
        long hours = Long.parseLong(requireParam(KEY_TASK_URGENT_WINDOW_HOURS));
        if (hours < 0) {
            throw new IllegalStateException("Tham so " + KEY_TASK_URGENT_WINDOW_HOURS + " khong duoc am: " + hours);
        }
        return hours;
    }

    /** Doc va parse "task_urgent_max_recipients" thanh so nguoi - nem IllegalStateException neu am (0 = tat thong bao viec gap). */
    @Override
    public long getTaskUrgentMaxRecipients() {
        long max = Long.parseLong(requireParam(KEY_TASK_URGENT_MAX_RECIPIENTS));
        if (max < 0) {
            throw new IllegalStateException("Tham so " + KEY_TASK_URGENT_MAX_RECIPIENTS + " khong duoc am: " + max);
        }
        return max;
    }

    /** Doc va parse "review_window_days" thanh so ngay - nem IllegalStateException neu khong duong (cua so 0 se dong moi danh gia ngay luc hoan tat). */
    @Override
    public long getReviewWindowDays() {
        long days = Long.parseLong(requireParam(KEY_REVIEW_WINDOW_DAYS));
        if (days <= 0) {
            throw new IllegalStateException("Tham so " + KEY_REVIEW_WINDOW_DAYS + " phai > 0: " + days);
        }
        return days;
    }

    /**
     * Doc va parse "booking_no_show_warning_minutes" (V152, 2026-12-17) thanh so phut - nem
     * IllegalStateException neu khong duong. BookingNoShowWarningJob dung canh bao Tasker chua
     * bam "Toi da den noi" sau scheduledAt + so phut nay (mac dinh 30).
     */
    @Override
    public long getBookingNoShowWarningMinutes() {
        long minutes = Long.parseLong(requireParam(KEY_BOOKING_NO_SHOW_WARNING_MINUTES));
        if (minutes <= 0) {
            throw new IllegalStateException("Tham so " + KEY_BOOKING_NO_SHOW_WARNING_MINUTES + " phai > 0: " + minutes);
        }
        return minutes;
    }

    /**
     * Doc va parse "booking_no_show_cancel_hours" (V152, 2026-12-17) thanh so gio - nem
     * IllegalStateException neu khong duong. CHI dung cho BookingNoShowAutoCancelJob (he thong tu
     * dong huy booking khi Tasker chua bam "Toi da den noi" sau scheduledAt + so gio nay, mac dinh
     * 2) - KHONG dung cho nut "Huy booking" thu cong cua Poster: Poster duoc bam ngay sau khi qua
     * scheduledAt (quyet dinh nguoi dung), khong phai cho het cua so nay (xem
     * BookingFacadeImpl.cancelForNoShowByPoster()).
     */
    @Override
    public long getBookingNoShowCancelHours() {
        long hours = Long.parseLong(requireParam(KEY_BOOKING_NO_SHOW_CANCEL_HOURS));
        if (hours <= 0) {
            throw new IllegalStateException("Tham so " + KEY_BOOKING_NO_SHOW_CANCEL_HOURS + " phai > 0: " + hours);
        }
        return hours;
    }

    /** Doc gia tri chuoi tho cua 1 tham so - nem IllegalStateException neu chua seed (loi cau hinh, khong phai loi nguoi dung). */
    private String requireParam(String key) {
        return repository.findByParamKey(key)
                .map(AdminSystemParameter::getParamValue)
                .orElseThrow(() -> new IllegalStateException("Thieu tham so he thong: " + key));
    }
}
