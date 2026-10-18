package vn.taskconnect.notification.dto.response;

import java.util.UUID;
import vn.taskconnect.notification.api.NotificationType;

/**
 * Ban tin nho day qua WebSocket moi lan co 1 thong bao moi (xem NotificationRealtimePublisher) -
 * mang ca unreadCount (de FE cap nhat badge chuong ngay) lan type/taskId/applicationId (de FE
 * tu suy ra query key can invalidate cho man hinh dang mo, vd danh sach Ung vien - xem quyet
 * dinh nguoi dung trong plan "man hinh dang mo tu cap nhat").
 */
public record NotificationPushMessage(NotificationType type, UUID taskId, UUID applicationId, long unreadCount) {
}
