package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu de bao Tasker biet don PENDING cua ho vua chuyen TIME_CHANGED_NEEDS_RECONFIRM vi
 * Poster doi "Thoi gian mong muon" (UC07 Tier 3), can xac nhan lai hoac rut. timeWasNegotiable = gio cu
 * la "thoa thuan", Poster vua chot gio lan dau (copy khac "doi gio").
 */
public record TaskTimeChangedNotice(UUID taskerId, UUID taskId, UUID applicationId, String taskTitle,
        boolean timeWasNegotiable) {
}
