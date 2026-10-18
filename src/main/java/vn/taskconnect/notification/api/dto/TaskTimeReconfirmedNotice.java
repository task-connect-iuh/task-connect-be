package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao Poster biet Tasker vua xac nhan lai van nhan viec sau khi chinh Poster doi
 * "Thoi gian mong muon" (UC07 Tier 3). Khong mang chatMessageId - tin SYSTEM tuong ung
 * (taskerReconfirmedAfterTimeChange) chi la 1 dong text thuong, khac TimeChangeReconfirmCard
 * (the co hanh dong) o chieu nguoc lai, nen khong can FE cuon toi dung tin.
 */
public record TaskTimeReconfirmedNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle,
        String taskerName) {
}
