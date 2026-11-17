package vn.taskconnect.chat.infrastructure;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.chat.service.ChatCallService;

/**
 * Kich hoat quet cuoc goi thoai het thoi gian do chuong theo lich co dinh - logic that nam o
 * ChatCallService.sweepStaleCalls(), file nay chi giu phan ky thuat (lich chay), cung mau InviteExpirySweeperJob.
 */
@Component
public class ChatCallSweepJob {

    private final ChatCallService callService;

    public ChatCallSweepJob(ChatCallService callService) {
        this.callService = callService;
    }

    /**
     * Chay moi 5 giay ke tu khi lan truoc KET THUC: cuoc goi nho phai den nguoi dung gan voi call_ring_timeout_seconds
     * (mac dinh 45 giay), nen nhip quet phai ngan hon nhieu so voi cac job het han khac (5 phut). 5 giay la con so SUY LUAN.
     */
    @Scheduled(initialDelayString = "PT10S", fixedDelayString = "PT5S")
    public void run() {
        callService.sweepStaleCalls();
    }
}
