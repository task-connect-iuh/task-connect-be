package vn.taskconnect.review.infrastructure;

import java.time.Instant;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publish tin hieu "danh gia cua application nay vua doi" len WebSocket
 * (/topic/booking/{applicationId}/reviews, 2026-10-07) - dung chung prefix "/topic/booking/"
 * voi BookingRealtimePublisher (ca 2 deu la kenh khoa theo applicationId, xem
 * StompAuthChannelInterceptor), KHONG phai vi day la du lieu cua module Booking - dat chung
 * prefix de tai su dung dung 1 gate xac quyen da co, khong phai mo prefix moi. Dung khi 1 ben
 * gui danh gia: ben da gui TRUOC DO (dang dung im o the "cho doi phuong") khong co cach nao
 * khac de biet danh gia vua duoc CONG KHAI CA HAI ma khong tai lai trang - truoc tinh nang nay
 * chi co ChatSystemMessages.REVIEWS_PUBLISHED la realtime (tin nhan Chat), con chinh du lieu
 * reviewPair hien tren man hinh thi khong tu cap nhat (xem docs/PROGRESS-REVIEW-MODULE.md).
 * Hoan lai publish den SAU KHI transaction bao quanh COMMIT xong, cung nguyen tac voi
 * BookingRealtimePublisher/ChatService.publish().
 */
@Component
public class ReviewRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public ReviewRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Publish 1 tin hieu "co danh gia moi/vua doi" - payload RONG ngoai moc thoi gian, client
     * luon tu goi lai GET /reviews de lay du lieu that (khong gui kem noi dung danh gia qua WS,
     * tranh 1 ben thay duoc du lieu truoc khi server xac nhan xong quyen xem).
     */
    public void publishReviewsUpdated(UUID applicationId, Instant updatedAt) {
        Runnable publish = () -> messagingTemplate.convertAndSend("/topic/booking/" + applicationId + "/reviews",
                new ReviewsUpdatedPing(updatedAt));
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

    /** Payload gui qua WebSocket - client doc updatedAt chi de debug, luon goi lai GET de lay du lieu that. */
    public record ReviewsUpdatedPing(Instant updatedAt) {
    }
}
