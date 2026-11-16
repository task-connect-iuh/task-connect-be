package vn.taskconnect.task.infrastructure;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.task.service.TaskExpiryService;

/**
 * Kich hoat quet viec OPEN qua gio hen theo lich co dinh (2026-11-13) - logic that nam o
 * TaskExpiryService.sweepOverdueTasks(), file nay chi giu phan ky thuat (lich chay), cung mau
 * InviteExpirySweeperJob.
 */
@Component
public class TaskExpiryJob {

    private final TaskExpiryService expiryService;

    public TaskExpiryJob(TaskExpiryService expiryService) {
        this.expiryService = expiryService;
    }

    /**
     * Bat dau 1 phut sau khi app khoi dong (cho Flyway xong), lap lai moi 5 phut ke tu khi lan truoc KET THUC.
     * 5 phut la con so SUY LUAN - bao qua gio hen/het han khong can chinh xac den phut, tre toi da 5 phut chap nhan duoc.
     */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
    public void run() {
        expiryService.sweepOverdueTasks();
    }
}
