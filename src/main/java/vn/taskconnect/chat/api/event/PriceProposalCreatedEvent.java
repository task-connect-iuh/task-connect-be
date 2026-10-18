package vn.taskconnect.chat.api.event;

import java.util.UUID;

/**
 * Mot de xuat gia moi vua duoc gui trong kenh chat cua 1 don ung tuyen (UC16). Su kien Spring
 * noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Chat publish
 * (ChatService.createPriceProposal()), module Notification lang nghe de bao ben con lai biet
 * (UC17). messageId la id cua chinh tin nhan PRICE_PROPOSAL vua tao - de FE cuon thang toi dung
 * card khi bam vao thong bao.
 */
public record PriceProposalCreatedEvent(UUID applicationId, UUID taskId, UUID proposerAccountId,
        UUID recipientAccountId, long amount, UUID messageId) {
}
