package vn.taskconnect.task.api.event;

import java.util.List;
import java.util.UUID;

/**
 * Mot cong viec OPEN vua qua gio hen ma con ung vien dang cho (bat dau an han, 2026-11-13). Su kien Spring
 * noi bo trong cung tien trinh (xem ADR-005) - TaskExpiryService publish 1 lan cho moi viec (job danh dau
 * overdue_notified_at nen khong bao lai), module Notification lang nghe de bao Poster va tung Tasker dang cho.
 */
public record TaskOverdueEvent(UUID taskId, UUID posterId, List<UUID> applicantTaskerIds, long graceHours) {
}
