package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao nguoi da gui de xuat doi lich biet de xuat cua minh vua bi ben kia Tu choi.
 * chatMessageId la tin nhan RESCHEDULE_PROPOSAL da bi Tu choi - de FE cuon thang toi dung card khi
 * bam vao thong bao.
 */
public record RescheduleProposalRejectedNotice(UUID recipientAccountId, UUID taskId, UUID applicationId,
        String taskTitle, String rejecterName, UUID chatMessageId) {
}
