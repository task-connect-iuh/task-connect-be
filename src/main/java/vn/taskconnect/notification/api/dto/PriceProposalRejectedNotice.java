package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao nguoi da gui de xuat gia biet de xuat cua minh vua bi ben kia Tu choi.
 * chatMessageId la tin nhan PRICE_PROPOSAL da bi Tu choi - de FE cuon thang toi dung card khi
 * bam vao thong bao. rejectedByPoster = true: nguoi nhan la Tasker va Poster van co the chon ho
 * theo gia goc cua cong viec - noi dung thong bao phai noi ro dieu nay.
 */
public record PriceProposalRejectedNotice(UUID recipientAccountId, UUID taskId, UUID applicationId, String taskTitle,
        String rejecterName, UUID chatMessageId, boolean rejectedByPoster) {
}
