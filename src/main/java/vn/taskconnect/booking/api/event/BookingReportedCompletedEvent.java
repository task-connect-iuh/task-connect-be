package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Tasker vua bam "Bao da xong", dang cho Poster nghiem thu. Su kien Spring noi bo trong cung
 * tien trinh, khong qua RabbitMQ (xem ADR-005) - Booking publish (BookingFacadeImpl.reportCompleted()),
 * module Notification lang nghe de bao Poster biet (UC17) - dung chung 1 su kien cho ca "Tasker
 * bao hoan thanh" lan "chua nghiem thu" (quyet dinh nguoi dung, khong them scheduler rieng).
 */
public record BookingReportedCompletedEvent(UUID applicationId, UUID taskId, UUID posterId) {
}
