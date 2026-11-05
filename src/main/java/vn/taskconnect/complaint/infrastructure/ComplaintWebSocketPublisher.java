package vn.taskconnect.complaint.infrastructure;

import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.taskconnect.complaint.api.dto.ComplaintMessageSummary;
import vn.taskconnect.complaint.api.dto.ComplaintSummary;

/**
 * Publish cap nhat thoi gian thuc cho 1 khieu nai len "/topic/complaints/{complaintId}" - khong mo
 * rong chat_channels (model chat hien tai chi 2 phia, khong du cho Admin tham gia luong 3 ben cua
 * khieu nai), xem Javadoc plan phase Complaint. Cung tinh than voi ChatRescheduleProposalRealtimePublisher
 * (module Chat) - runAfterCommit() de khong publish som hon luc transaction thuc su commit.
 */
@Component
public class ComplaintWebSocketPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public ComplaintWebSocketPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** Publish 1 dong tin nhan/de xuat/he thong moi vao thread. */
    public void publishMessage(UUID complaintId, ComplaintMessageSummary message) {
        runAfterCommit(() -> messagingTemplate.convertAndSend(topic(complaintId), message));
    }

    /** Publish trang thai khieu nai vua doi (AGREED/WITHDRAWN/ARBITRATION/RESOLVED/REJECTED). */
    public void publishStatusChange(UUID complaintId, ComplaintSummary complaint) {
        runAfterCommit(() -> messagingTemplate.convertAndSend(topic(complaintId) + "/status", complaint));
    }

    private String topic(UUID complaintId) {
        return "/topic/complaints/" + complaintId;
    }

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
