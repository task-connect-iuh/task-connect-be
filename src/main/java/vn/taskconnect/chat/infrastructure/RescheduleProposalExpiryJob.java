package vn.taskconnect.chat.infrastructure;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.chat.service.ChatService;

/**
 * Kich hoat quet de xuat doi gio (RESCHEDULE_PROPOSAL) het han theo lich co dinh - logic that nam o
 * ChatService.sweepExpiredRescheduleProposals(), file nay chi giu phan ky thuat (lich chay), cung mau
 * InviteExpirySweeperJob (module Task).
 */
@Component
public class RescheduleProposalExpiryJob {

    private final ChatService chatService;

    public RescheduleProposalExpiryJob(ChatService chatService) {
        this.chatService = chatService;
    }

    /**
     * Chay sau 1 phut ke tu luc khoi dong roi lap lai moi 5 phut ke tu khi lan truoc KET THUC. 5 phut la con so
     * SUY LUAN (cung nhip voi TaskExpiryJob) - du de de xuat het han khong treo qua lau, nhung viec chan nut di chuyen
     * da nam o BE (RESCHEDULE_PENDING) nen do tre toi da 5 phut khong gay sai lech nghiep vu.
     */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
    public void run() {
        chatService.sweepExpiredRescheduleProposals();
    }
}
