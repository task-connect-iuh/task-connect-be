package vn.taskconnect.chat.api.event;

import java.util.UUID;

/**
 * Mot de xuat doi lich moi vua duoc gui trong kenh chat cua 1 don ung tuyen (UC16 muc 9). Su kien
 * Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Chat publish
 * (ChatService.createRescheduleProposal()), module Notification lang nghe de bao ben con lai biet
 * (UC17). messageId la id cua chinh tin nhan RESCHEDULE_PROPOSAL vua tao - de FE cuon thang toi
 * dung card khi bam vao thong bao.
 */
public record RescheduleProposalCreatedEvent(UUID applicationId, UUID taskId, UUID proposerAccountId,
        UUID recipientAccountId, UUID messageId) {
}
