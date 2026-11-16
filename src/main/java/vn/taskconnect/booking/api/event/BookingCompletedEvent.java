package vn.taskconnect.booking.api.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Poster vua xac nhan hoan tat. Su kien Spring noi bo trong cung tien trinh, khong qua RabbitMQ
 * (xem ADR-005) - Booking publish (BookingFacadeImpl.confirmCompletion()), module Notification
 * lang nghe (BookingCompletedListener) va quat thong bao tuy theo cach thanh toan:
 * - Giu tien qua he thong (cashPayment=false): giai ngan that da chay xong trong cung transaction,
 *   taskerNetAmount la so tien thuc nhan; Tasker nhan "da xac nhan hoan tat" + "nhan tien".
 * - Tra tien mat truc tiep (cashPayment=true, 2026-11-08): khong co giai ngan, taskerNetAmount = 0;
 *   platformFeeAmount/platformFeeDueAt la nghia vu nop phi nen tang vua tao cho Tasker (null khi
 *   cashPayment=false). Truoc day nhanh nay KHONG phat su kien nen khong ai nhan thong bao.
 * Ca hai nhanh deu moi Poster danh gia (Tasker duoc nhac danh gia ngay trong thong bao "da xac nhan hoan tat").
 */
public record BookingCompletedEvent(UUID applicationId, UUID taskId, UUID posterId, UUID taskerId,
        long taskerNetAmount, boolean cashPayment, Long platformFeeAmount, Instant platformFeeDueAt) {
}
