package vn.taskconnect.booking.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Booking bi Tasker tu huy giua chung khi dang MOVING/ARRIVED/WORKING (V152, 2026-12-17). Su kien
 * Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - module Notification
 * lang nghe de bao CA Poster (huy) va Tasker (vi pham).
 */
public record BookingCancelledMidJobEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId,
        boolean sanctioned, Instant sanctionedUntil) {
}
