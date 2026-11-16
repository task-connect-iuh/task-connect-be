package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao nguoi da gui de xuat doi lich biet de xuat cua minh vua tu het han (gio hen van giu nguyen).
 * recipientAccountId la nguoi gui de xuat; otherPartyAccountId la ben con lai - dung de danh dau da doc thong bao
 * "de xuat doi gio" cu cua ben do (RESCHEDULE_PROPOSAL_CREATED), vi de xuat khong con y nghia. chatMessageId la tin
 * nhan RESCHEDULE_PROPOSAL da het han - de FE cuon thang toi dung card khi bam vao thong bao.
 */
public record RescheduleProposalExpiredNotice(UUID recipientAccountId, UUID otherPartyAccountId, UUID taskId,
        UUID applicationId, String taskTitle, UUID chatMessageId) {
}
