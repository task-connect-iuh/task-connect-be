package vn.taskconnect.task.api.event;

import java.util.List;
import java.util.UUID;

/**
 * Mot cong viec OPEN vua tu dong het han (EXPIRED, 2026-11-13) - qua gio hen ma chua giao ai (het an han,
 * hoac khong co ung vien nao nen het han ngay). Su kien Spring noi bo (xem ADR-005) - TaskExpiryService
 * publish 1 lan cho moi viec, module Notification lang nghe de bao Poster va cac Tasker con don "song" bi dong theo.
 */
public record TaskExpiredEvent(UUID taskId, UUID posterId, List<UUID> applicantTaskerIds) {
}
