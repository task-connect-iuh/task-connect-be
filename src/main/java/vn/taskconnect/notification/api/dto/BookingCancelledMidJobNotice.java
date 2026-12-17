package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/** Du lieu de bao Poster biet Tasker vua tu huy booking khi dang lam giua chung (MOVING/ARRIVED/WORKING). */
public record BookingCancelledMidJobNotice(UUID posterId, UUID taskId, UUID applicationId, String taskTitle) {
}
