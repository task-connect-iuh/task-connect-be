package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Cong viec vua dong (CLOSED) sau khi ca hai ben da cong khai danh gia. Su kien Spring noi bo
 * trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) - Booking publish
 * (BookingFacadeImpl.closeTaskAfterReviews(), noi da san ca posterId/taskerId cua booking),
 * module Notification lang nghe de bao CA HAI ben (UC17).
 */
public record TaskClosedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
}
