package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Tasker vua bam "Toi da den noi" (booking MOVING -> ARRIVED). Su kien Spring noi bo trong cung
 * tien trinh, khong qua RabbitMQ (xem ADR-005) - Booking publish (BookingFacadeImpl.markArrived()),
 * module Notification lang nghe de bao Poster biet (yeu cau nguoi dung 2026-10-28).
 */
public record BookingTaskerArrivedEvent(UUID applicationId, UUID taskId, UUID posterId) {
}
