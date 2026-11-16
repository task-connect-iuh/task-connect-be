package vn.taskconnect.notification.api;

/**
 * Vai tro cua nguoi nhan trong giao dich ma 1 thong bao noi toi (cot notification_items.recipient_role,
 * V100) - 1 tai khoan co the vua la Poster vua la Tasker nen cung 1 nguoi co the nhan thong bao o ca 2
 * vai tro. FE dung de dan nhan tung dong, loc theo vai tro va doi activeRole truoc khi dieu huong (route
 * chi tiet viec cua Poster/Tasker bi RoleGuard gioi han theo vai tro).
 */
public enum NotificationRecipientRole {

    /** Nguoi nhan la Task Poster (chu cong viec) trong giao dich nay. */
    POSTER,

    /** Nguoi nhan la Tasker (nguoi ung tuyen/nhan viec) trong giao dich nay. */
    TASKER
}
