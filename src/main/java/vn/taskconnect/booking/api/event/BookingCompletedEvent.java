package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Poster vua xac nhan hoan tat (nghiem thu) VA giai ngan that da chay xong trong cung
 * transaction. Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ (xem ADR-005) -
 * Booking publish (BookingFacadeImpl.confirmCompletion()), module Notification lang nghe va
 * quat ra NHIEU thong bao tu 1 su kien nay: "da nghiem thu" + "nhan tien" cho Tasker, "duoc moi
 * danh gia" cho ca hai ben (UC17) - xem BookingCompletedListener.
 */
public record BookingCompletedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId,
        long taskerNetAmount) {
}
