package vn.taskconnect.chat.infrastructure;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.UUID;
import vn.taskconnect.chat.dto.response.ChatMessageResponse;

/**
 * Publish trang thai de xuat doi lich (RESCHEDULE_PROPOSAL) len WebSocket rieng cho man "chi tiet
 * viec" (PostAssignmentFlow.tsx) - khac voi publish(parties, response) da co san trong ChatService
 * (chi broadcast vao khung chat qua "/topic/chat/{applicationId}"). Ben KHONG hanh dong (vd Poster
 * khi Tasker vua gui de xuat, hoac nguoc lai luc Dong y/Tu choi/Thu hoi) thay duoc the trang thai
 * ngay tai man chi tiet viec ma khong can mo Tin nhan hay tai lai trang - cung tinh than voi
 * TaskExtraCostRealtimePublisher (module Task) va BookingRealtimePublisher (module Booking), dung
 * chung tien to topic "/topic/booking/{applicationId}/...". Publisher nay song trong module Chat
 * (khong phai Booking) vi du lieu RESCHEDULE_PROPOSAL thuoc so huu chat_messages - theo nguyen tac
 * "ha tang messaging dat trong infrastructure/ cua module so huu luong do" (xem 10-module-boundary.md).
 *
 * <p>Gui nguyen ChatMessageResponse (khong phai 1 "ping") de FE doc thang proposalStatus/
 * proposedTime/senderAccountId ma khong can goi lai REST GET .../reschedule-proposals/pending.
 */
@Component
public class ChatRescheduleProposalRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public ChatRescheduleProposalRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** Publish 1 ban tin trang thai de xuat moi - goi sau MOI lan tao/Dong y/Tu choi/Thu hoi. */
    public void publishProposalChange(UUID applicationId, ChatMessageResponse response) {
        runAfterCommit(
                () -> messagingTemplate.convertAndSend("/topic/booking/" + applicationId + "/reschedule-proposal", response));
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
