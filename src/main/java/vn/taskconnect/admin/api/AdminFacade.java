package vn.taskconnect.admin.api;

import java.math.BigDecimal;

/**
 * Be mat cong khai duy nhat cua module Admin. Module khac chi duoc goi qua day, cam import
 * entity trong {@code admin.entity} hoac inject repository cua module Admin. Dot nay chi lam
 * phan doc nguong van hanh (admin_system_parameters) can cho Chat/Task/Booking - cac phan con
 * lai cua module Admin (duyet ho so, khieu nai, dashboard) chua lam.
 */
public interface AdminFacade {

    /** Ty le phi nen tang tren fee_base (vd 0.08 = 8%), doc tu tham so "platform_fee_rate". */
    BigDecimal getPlatformFeeRate();

    /** So don INVITED toi da dong thoi cho 1 cong viec, doc tu tham so "max_concurrent_invites_per_task". */
    int getMaxConcurrentInvitesPerTask();

    /** So gio truoc khi 1 loi moi tu dong het han, doc tu tham so "invite_expiry_hours". */
    long getInviteExpiryHours();

    /** So phut toi da de con thu hoi 1 tin nhan chat, doc tu tham so "chat_message_recall_window_minutes". */
    long getChatMessageRecallWindowMinutes();

    /** So tin nhan toi da duoc ghim dong thoi/kenh, doc tu tham so "chat_max_pinned_messages_per_channel". */
    int getChatMaxPinnedMessagesPerChannel();

    /** So anh toi da/1 tin nhan IMAGE, doc tu tham so "chat_image_max_count_per_message". */
    int getChatImageMaxCountPerMessage();

    /** Dung luong toi da 1 anh (MB), doc tu tham so "chat_image_max_size_mb". */
    long getChatImageMaxSizeMb();

    /** So video toi da/1 tin nhan VIDEO, doc tu tham so "chat_video_max_count_per_message". */
    int getChatVideoMaxCountPerMessage();

    /** Dung luong toi da 1 video (MB), doc tu tham so "chat_video_max_size_mb". */
    long getChatVideoMaxSizeMb();

    /** Thoi luong toi da 1 video (giay), doc tu tham so "chat_video_max_duration_seconds". */
    long getChatVideoMaxDurationSeconds();

    /** So file toi da/1 tin nhan FILE, doc tu tham so "chat_file_max_count_per_message". */
    int getChatFileMaxCountPerMessage();

    /** Dung luong toi da 1 file tai lieu (MB), doc tu tham so "chat_file_max_size_mb". */
    long getChatFileMaxSizeMb();

    /** Thoi luong toi da 1 tin nhan thoai (giay), doc tu tham so "chat_voice_max_duration_seconds". */
    long getChatVoiceMaxDurationSeconds();

    /** Dung luong toi da 1 tin nhan thoai (MB), doc tu tham so "chat_voice_max_size_mb". */
    long getChatVoiceMaxSizeMb();

    /** So phut toi da Poster duoc thanh toan escrow qua PayOS truoc khi tu huy, doc tu tham so "escrow_payment_timeout_minutes". */
    long getEscrowPaymentTimeoutMinutes();

    /** Gio trong ngay (gio Viet Nam, 0-23) gui nhac lich cho viec hen ngay hom sau, doc tu tham so "booking_reminder_hour_of_day". */
    int getBookingReminderHourOfDay();

    /** Khoang cach toi thieu (phut) giua gio hen 2 viec cua cung 1 Tasker, doc tu tham so "booking_conflict_window_minutes"; nho hon la trung gio. */
    long getBookingConflictWindowMinutes();

    /** Khoang cach toi thieu (phut) tu luc dang viec / sua gio hen / chon Tasker den gio hen cua viec con OPEN, doc tu tham so "task_min_lead_minutes" (V114, mac dinh 180). */
    long getTaskMinLeadMinutes();

    /** So gio an han ke tu gio hen cho viec OPEN da co ung vien dang cho truoc khi tu het han, doc tu tham so "task_expiry_grace_hours" (V114, mac dinh 24). */
    long getTaskExpiryGraceHours();

    /** So gio toi da tu luc dang den gio hen de viec duoc coi la viec gap (ngoai ra viec hen trong cung ngay Viet Nam cung la gap), doc tu tham so "task_urgent_window_hours" (V115, mac dinh 6). */
    long getTaskUrgentWindowHours();

    /** So Tasker toi da nhan thong bao cho 1 viec gap (chon theo khoang cach tang dan), doc tu tham so "task_urgent_max_recipients" (V116, mac dinh 50). */
    long getTaskUrgentMaxRecipients();

    /** So phut truoc gio hen ma de xuat doi gio chua duyet tu het han (va khong tao duoc de xuat moi), doc tu tham so "reschedule_proposal_expiry_lead_minutes" (V117, mac dinh 60). */
    long getRescheduleProposalExpiryLeadMinutes();

    /** So phut truoc gio hen ma Tasker moi bam duoc "Bat dau di chuyen", doc tu tham so "booking_start_moving_lead_minutes" (V119, mac dinh 180). */
    long getBookingStartMovingLeadMinutes();

    /** So giay do chuong toi da cua cuoc goi thoai trong app, doc tu tham so "call_ring_timeout_seconds" (V120, mac dinh 45). */
    long getCallRingTimeoutSeconds();

    /** So giay toi da cho may nguoi nhan xac nhan RINGING (app dang o tien canh), doc tu tham so "call_ring_ack_timeout_seconds" (V121, mac dinh 10). */
    long getCallRingAckTimeoutSeconds();

    /** So ngay ke tu luc cong viec hoan tat de hai ben gui danh gia, doc tu tham so "review_window_days"; het han thi dong chat/Task va khoa gui danh gia. */
    long getReviewWindowDays();
}
