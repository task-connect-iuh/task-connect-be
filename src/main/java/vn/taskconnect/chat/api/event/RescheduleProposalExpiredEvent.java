package vn.taskconnect.chat.api.event;

import java.util.UUID;

/**
 * Mot de xuat doi lich chua duyet vua tu het han (UC16 muc 9, 2026-11-16). Su kien Spring noi bo trong cung tien
 * trinh, khong qua RabbitMQ (xem ADR-005) - Chat publish (ChatService.sweepExpiredRescheduleProposals()), module
 * Notification lang nghe de bao nguoi da gui de xuat biet va danh dau da doc thong bao cu cua ben con lai (UC17).
 * messageId la id cua tin nhan RESCHEDULE_PROPOSAL vua het han - de FE cuon thang toi dung card khi bam vao thong bao.
 */
public record RescheduleProposalExpiredEvent(UUID applicationId, UUID taskId, UUID proposerAccountId,
        UUID otherPartyAccountId, UUID messageId) {
}
