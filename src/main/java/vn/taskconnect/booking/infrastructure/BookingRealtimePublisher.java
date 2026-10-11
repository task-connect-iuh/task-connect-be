package vn.taskconnect.booking.infrastructure;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.taskconnect.booking.api.BookingStatus;

/**
 * Publish cap nhat THAT cua 1 booking len WebSocket - vi tri Tasker
 * (/topic/booking/{applicationId}/location, 2026-10-07 Vong A) VA thay doi trang thai
 * (/topic/booking/{applicationId}/status, them cung ngay - truoc do Poster/Tasker o ben KHONG
 * hanh dong phai tai lai trang moi thay duoc cap nhat cua ben kia, chi SYSTEM message trong
 * Chat la realtime, xem docs/PROGRESS-BOOKING-MODULE.md). Ten class roi tu
 * BookingLocationPublisher sang BookingRealtimePublisher cho dung pham vi trach nhiem moi. Ha
 * tang ky thuat (khong phai Facade module khac) nen BookingFacadeImpl duoc inject truc tiep,
 * khong vi pham ranh gioi module (10-module-boundary.md). Hoan lai publish den SAU KHI
 * transaction bao quanh COMMIT xong (neu dang co transaction) - cung nguyen tac voi
 * ChatService.publish()/doPublish() - de tranh WS gui truoc khi du lieu da ghi xong, client
 * nhan tin roi goi lai REST doc ra du lieu cu.
 */
@Component
public class BookingRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public BookingRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** Publish 1 ban tin vi tri moi - xem Javadoc class ve thoi diem publish thuc su (truoc/sau commit). */
    public void publishLocation(UUID applicationId, BigDecimal lat, BigDecimal lng, Instant updatedAt) {
        runAfterCommit(() -> messagingTemplate.convertAndSend("/topic/booking/" + applicationId + "/location",
                new BookingLocationPing(lat, lng, updatedAt)));
    }

    /**
     * Publish 1 ban tin trang thai moi - goi sau MOI lan Booking chuyen trang thai
     * (startMoving/markArrived/startWorking/reportCompleted/confirmCompletion), de ben khong
     * hanh dong thay duoc ngay khong can tai lai trang.
     */
    public void publishStatusChange(UUID applicationId, BookingStatus status, Instant updatedAt) {
        runAfterCommit(() -> messagingTemplate.convertAndSend("/topic/booking/" + applicationId + "/status",
                new BookingStatusPing(status, updatedAt)));
    }

    /** Hoan lai 1 hanh dong publish den sau khi transaction hien tai commit xong (neu co) - xem Javadoc class. */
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

    /** Payload gui qua WebSocket moi lan Tasker cap nhat vi tri. */
    public record BookingLocationPing(BigDecimal lat, BigDecimal lng, Instant updatedAt) {
    }

    /** Payload gui qua WebSocket moi lan booking chuyen trang thai. */
    public record BookingStatusPing(BookingStatus status, Instant updatedAt) {
    }
}
