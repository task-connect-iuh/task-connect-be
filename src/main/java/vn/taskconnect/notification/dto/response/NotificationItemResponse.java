package vn.taskconnect.notification.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.notification.api.NotificationRecipientRole;
import vn.taskconnect.notification.api.NotificationType;

/**
 * 1 dong trong trang "Thong bao" (UC17) - FE tu chon icon theo type va route dich khi bam
 * "Ve viec ...". chatMessageId chi khac null cho 3 loai PRICE_PROPOSAL_* - FE dung de cuon
 * thang toi dung card trong khung chat thay vi chi mo hoi thoai. recipientRole (V100) cho FE dan
 * nhan "Dang viec"/"Nhan viec" va doi dung vai tro truoc khi dieu huong, null voi dong cu khong
 * xac dinh duoc.
 */
public record NotificationItemResponse(UUID id, NotificationType type, NotificationRecipientRole recipientRole,
        String title, String body, UUID taskId, UUID applicationId, UUID chatMessageId, UUID complaintId,
        boolean moneyRelated, boolean read, Instant createdAt) {
}
