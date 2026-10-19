package vn.taskconnect.chat.api.event;

import java.util.UUID;

/**
 * Mot de xuat gia vua duoc ben khong phai nguoi tao Dong y (UC16). Su kien Spring noi bo trong
 * cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Chat publish
 * (ChatService.acceptPriceProposal()), module Notification lang nghe de bao nguoi da gui de
 * xuat biet (UC17). messageId la id cua tin nhan PRICE_PROPOSAL vua duoc Dong y - de FE cuon
 * thang toi dung card khi bam vao thong bao.
 */
public record PriceProposalAcceptedEvent(UUID applicationId, UUID taskId, UUID proposerAccountId,
        UUID accepterAccountId, long amount, UUID messageId) {
}
