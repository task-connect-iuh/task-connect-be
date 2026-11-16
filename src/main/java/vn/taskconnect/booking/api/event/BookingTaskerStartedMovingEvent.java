package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Tasker vua bam "Bat dau di chuyen" (booking CONFIRMED -> MOVING). Su kien Spring noi bo trong
 * cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Booking publish
 * (BookingFacadeImpl.startMoving()), module Notification lang nghe de bao Poster biet (yeu cau
 * nguoi dung 2026-10-28, khi bo tin SYSTEM khoi so tin chua doc cua chat).
 */
public record BookingTaskerStartedMovingEvent(UUID applicationId, UUID taskId, UUID posterId) {
}
