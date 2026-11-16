package vn.taskconnect.admin.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.admin.entity.AdminSystemParameter;
import vn.taskconnect.admin.repository.AdminSystemParameterRepository;

/** Trien khai duy nhat cua AdminFacade - khong module nao khac trong admin duoc implements interface nay. */
@Service
class AdminFacadeImpl implements AdminFacade {

    private static final String KEY_PLATFORM_FEE_RATE = "platform_fee_rate";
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
    private static final String KEY_TASK_URGENT_MAX_RECIPIENTS = "task_urgent_max_recipients";

    private final AdminSystemParameterRepository repository;

    AdminFacadeImpl(AdminSystemParameterRepository repository) {
        this.repository = repository;
    }

    /** Doc va parse "platform_fee_rate" thanh BigDecimal - nem loi ky thuat neu seed bi thieu/hong. */
    @Override
    public BigDecimal getPlatformFeeRate() {
        return new BigDecimal(requireParam(KEY_PLATFORM_FEE_RATE));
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

    /** Doc gia tri chuoi tho cua 1 tham so - nem IllegalStateException neu chua seed (loi cau hinh, khong phai loi nguoi dung). */
    private String requireParam(String key) {
        return repository.findByParamKey(key)
                .map(AdminSystemParameter::getParamValue)
                .orElseThrow(() -> new IllegalStateException("Thieu tham so he thong: " + key));
    }
}
