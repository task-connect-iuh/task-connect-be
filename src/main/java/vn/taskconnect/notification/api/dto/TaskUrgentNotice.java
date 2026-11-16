package vn.taskconnect.notification.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Du lieu de bao 1 Tasker biet co VIEC GAP moi phu hop nang luc cua ho (2026-11-15) - chi gui cho Tasker dang bat
 * "Dang nhan viec moi" va "Nhan viec gap". scheduledAt la gio hen cua viec (co the null neu viec bi doi gio ve null
 * giua luc gui, khi do thong bao bo cau gio).
 */
public record TaskUrgentNotice(UUID taskerId, UUID taskId, String taskTitle, Instant scheduledAt) {
}
