package vn.taskconnect.booking.api.event;

import java.util.UUID;

/**
 * Da qua AdminFacade.getBookingNoShowWarningMinutes() sau scheduledAt ma Tasker chua bam "Toi da
 * den noi" (V152, 2026-12-17). Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ
 * (xem ADR-005) - Booking publish (BookingNoShowWarningJob), module Notification lang nghe de
 * canh bao Tasker (UC17).
 */
public record BookingNoShowWarningEvent(UUID applicationId, UUID taskId, UUID taskerId) {
}
