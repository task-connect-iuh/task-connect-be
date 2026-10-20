package vn.taskconnect.notification.infrastructure;

import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.taskconnect.notification.api.NotificationType;
import vn.taskconnect.notification.dto.response.NotificationPushMessage;

/**
 * Publish 1 ban tin nho moi lan NotificationFacadeImpl ghi xong 1 dong notification_items -
 * dung lai dung kenh "/user/{accountId}/queue/..." ma ChatService.doPublish() da dung cho badge
 * Inbox (xem StompPrincipal/StompAuthChannelInterceptor comment "/user/.../queue/inbox" - kenh
 * nay da tu gioi han dung 1 tai khoan qua co che convertAndSendToUser cua Spring, khong can gate
 * rieng o StompAuthChannelInterceptor). Dung "/queue/notifications" (khac "/queue/inbox" cua
 * Chat) de FE phan biet duoc 2 nguon badge rieng (chuong Thong bao vs Inbox tin nhan - xem
 * quyet dinh nguoi dung "tach biet khoi badge tin nhan cua Chat" trong plan).
 */
@Component
public class NotificationRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public NotificationRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** Publish 1 thong bao moi cho dung 1 tai khoan - goi sau MOI lan NotificationFacadeImpl ghi thanh cong 1 dong. */
    public void publishNew(UUID recipientAccountId, NotificationType type, UUID taskId, UUID applicationId,
            long unreadCount) {
        NotificationPushMessage message = new NotificationPushMessage(type, taskId, applicationId, unreadCount);
        runAfterCommit(() -> messagingTemplate.convertAndSendToUser(recipientAccountId.toString(),
                "/queue/notifications", message));
    }

    /** Hoan lai publish den sau khi transaction hien tai commit xong (neu co) - cung nguyen tac voi TaskExtraCostRealtimePublisher. */
    private void runAfterCommit(Runnable publish) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish.run();
                }
            });
        } else {
            publish.run();
        }
    }
}
