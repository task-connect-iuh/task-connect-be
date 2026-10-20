package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao nguoi da gui de xuat gia biet de xuat cua minh vua duoc ben kia Dong y.
 * chatMessageId la tin nhan PRICE_PROPOSAL da duoc Dong y - de FE cuon thang toi dung card khi
 * bam vao thong bao.
 */
public record PriceProposalAcceptedNotice(UUID recipientAccountId, UUID taskId, UUID applicationId, String taskTitle,
        String accepterName, long amount, UUID chatMessageId) {
}
