package vn.taskconnect.chat.api.event;

import java.util.UUID;

/**
 * Mot de xuat doi lich vua bi ben khong phai nguoi tao Tu choi (UC16 muc 9). Su kien Spring noi bo
 * trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Chat publish
 * (ChatService.rejectRescheduleProposal()), module Notification lang nghe de bao nguoi da gui de
 * xuat biet (UC17). messageId la id cua tin nhan RESCHEDULE_PROPOSAL vua bi Tu choi - de FE cuon
 * thang toi dung card khi bam vao thong bao.
 */
public record RescheduleProposalRejectedEvent(UUID applicationId, UUID taskId, UUID proposerAccountId,
        UUID rejecterAccountId, UUID messageId) {
}
