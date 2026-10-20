package vn.taskconnect.task.infrastructure;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.UUID;
import vn.taskconnect.task.dto.response.ExtraCostMoneySummaryResponse;

/**
 * Publish ban tin "Chi phi phat sinh" moi len WebSocket (2026-10-14, yeu cau nguoi dung) - moi
 * lan TaskExtraCostService.submit()/withdraw()/approve()/reject()/topUp() doi ExtraCostMoneySummaryResponse
 * thanh cong, ben KHONG hanh dong (Poster khi Tasker vua dang, hoac Tasker khi Poster vua duyet/
 * tu choi) thay ngay khong can tai lai trang - truoc do PostAssignmentFlow.tsx khong co kenh
 * realtime nao cho phan nay (khac useBookingStatusSocket da co san cho trang thai di chuyen/lam
 * viec), con InboxPage.tsx chi tinh co tai lai dung luc co SYSTEM message kem theo (approve/
 * reject/withdraw), bo sot luc Tasker dang batch moi (submit() gui tin EXTRA_COST_BATCH, khong
 * phai SYSTEM). Cung dung topic "/topic/booking/{applicationId}/..." voi
 * BookingRealtimePublisher (module Booking) de FE dung chung 1 quy uoc dat ten kenh theo
 * applicationId, nhung publisher nay song trong module Task vi du lieu
 * TaskExtraCostBatch/TaskExtraCostItem thuoc so huu cua Task (dung nguyen tac "ha tang messaging
 * dat trong infrastructure/ cua module so huu luong do", xem 10-module-boundary.md) - KHONG tai
 * su dung truc tiep class BookingRealtimePublisher vi do la infrastructure NOI BO cua module
 * Booking, module khac chi duoc import tu api/.
 *
 * <p>Gui nguyen ExtraCostMoneySummaryResponse (khong phai chi 1 "ping" bao doi) de FE cap nhat
 * ngay khong can goi lai REST GET /extra-costs/summary, cung tinh than voi cach cac method cua
 * TaskExtraCostService da tra ve dung kieu nay cho chinh nguoi goi.
 */
@Component
public class TaskExtraCostRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public TaskExtraCostRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** Publish 1 ban tin tong hop tien moi - goi sau MOI lan batch chi phi phat sinh doi trang thai hoac nap them. */
    public void publishSummaryChange(UUID applicationId, ExtraCostMoneySummaryResponse summary) {
        runAfterCommit(() -> messagingTemplate.convertAndSend("/topic/booking/" + applicationId + "/extra-costs", summary));
    }

    /** Hoan lai publish den sau khi transaction hien tai commit xong (neu co) - cung nguyen tac voi BookingRealtimePublisher. */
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
