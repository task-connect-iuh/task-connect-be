package vn.taskconnect.task.api.event;

import java.util.UUID;

/**
 * Tasker vua chap nhan mot loi moi truc tiep (TaskApplicationService.acceptInvite()) - don
 * chuyen INVITED -> PENDING, tu gio la mot ung vien binh thuong cho Poster bam "Chon nguoi
 * nay" (UC11). Module Notification lang nghe de bao POSTER biet (UC17, xem ADR-005).
 *
 * <p>Khac TaskApplicationCreatedEvent (Tasker tu ung tuyen): o day Poster la nguoi khoi xuong
 * nen cau thong bao noi "da nhan loi moi cua ban", khong phai "vua ung tuyen".
 */
public record TaskInviteAcceptedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
