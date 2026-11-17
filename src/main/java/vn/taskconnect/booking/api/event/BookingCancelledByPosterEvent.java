package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Poster vua huy 1 booking dang CONFIRMED truoc gio hen (tinh nang moi 2026-11-11). Su kien
 * Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Booking publish
 * (BookingFacadeImpl.cancelByPoster()), module Notification lang nghe de bao Tasker biet (UC17).
 */
public record BookingCancelledByPosterEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
