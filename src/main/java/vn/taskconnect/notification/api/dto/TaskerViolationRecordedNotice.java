package vn.taskconnect.notification.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Du lieu de bao Tasker biet vua bi ghi nhan 1 vi pham (khong den gio hen hoac tu huy giua
 * chung). sanctioned=true kem sanctionedUntil khi day la vi pham thu 2 tro di trong vong 1 thang
 * (khoa 3 ngay); sanctioned=false khi moi la lan dau (chi canh bao, chua khoa).
 */
public record TaskerViolationRecordedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle,
        boolean sanctioned, Instant sanctionedUntil) {
}
