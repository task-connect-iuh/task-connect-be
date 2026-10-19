package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao ben con lai biet vua co 1 de xuat doi lich moi gui trong kenh chat (UC16 muc 9).
 * chatMessageId la tin nhan RESCHEDULE_PROPOSAL vua tao - de FE cuon thang toi dung card khi bam
 * vao thong bao.
 */
public record RescheduleProposalCreatedNotice(UUID recipientAccountId, UUID taskId, UUID applicationId,
        String taskTitle, String proposerName, UUID chatMessageId) {
}
