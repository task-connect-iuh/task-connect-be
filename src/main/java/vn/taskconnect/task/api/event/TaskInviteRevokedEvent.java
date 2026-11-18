package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Poster vua tu thu hoi mot loi moi Tasker chua phan hoi
 * (TaskApplicationService.revokeInvite(), tinh nang moi 2026-11-16). Module Notification lang
 * nghe de bao TASKER biet (UC17, xem ADR-005) - Tasker da nhan thong bao "ban duoc moi" truoc
 * do nen phai duoc bao khi loi moi do khong con hieu luc, neu khong ho se bam Chap nhan va gap
 * loi khong hieu vi sao.
 */
public record TaskInviteRevokedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
