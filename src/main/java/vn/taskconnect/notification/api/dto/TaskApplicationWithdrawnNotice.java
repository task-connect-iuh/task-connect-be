package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet mot Tasker vua Rut ung tuyen/Khong quan tam nua khoi cong viec cua ho. */
public record TaskApplicationWithdrawnNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle,
        String taskerName) {
}
