package vn.taskconnect.booking.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Den moc nhac lich (20:00 gio Viet Nam toi hom truoc ngay hen) cho 1 booking da CONFIRMED - BookingReminderJob
 * publish sau khi danh dau reminderSentAt (2026-11-04). Su kien Spring noi bo trong cung tien trinh,
 * khong qua RabbitMQ (xem ADR-005) - module Notification lang nghe va gui nhac cho CA Poster lan Tasker.
 * scheduledAt la gio Tasker CO MAT tai noi lam viec (quyet dinh nguoi dung 2026-11-04), khong phai gio
 * xuat phat.
 */
public record BookingScheduleReminderDueEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId,
        Instant scheduledAt) {
}
