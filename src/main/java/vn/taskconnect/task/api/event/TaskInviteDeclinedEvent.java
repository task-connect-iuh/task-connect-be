package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Tasker vua tu choi mot loi moi truc tiep (TaskApplicationService.declineInvite()) - kenh
 * chat da dong, cap task+tasker nay bi chan moi lai vinh vien. Module Notification lang nghe
 * de bao POSTER biet (UC17, xem ADR-005) - truoc 2026-11-16 Poster hoan toan khong duoc bao gi
 * khi loi moi bi tu choi.
 */
public record TaskInviteDeclinedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
