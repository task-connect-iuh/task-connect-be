package vn.taskconnect.booking.api;

/**
 * Ly do 1 booking dat trang thai CANCELLED (V152, 2026-12-17, quyet dinh nguoi dung) - truoc V152
 * cot nay khong ton tai, 4 duong huy deu dan den cung mot CANCELLED khong phan biet duoc. Cac dong
 * CANCELLED tao truoc V152 duoc backfill ngay trong migration do (xem
 * V152__add_booking_cancellation_reason_and_no_show_columns.sql).
 */
public enum CancellationReason {
    /** Escrow PENDING het han thanh toan qua PayOS - xem Booking.cancelFromPendingEscrow(). */
    ESCROW_PAYMENT_EXPIRED,
    /** Poster tu bam "Huy booking" khi con du gio truoc scheduledAt - xem Booking.cancelByPoster(). */
    POSTER_CANCELLED,
    /** Tasker khong bam "Toi da den noi" dung han (he thong tu dong huy hoac Poster tu bam sau khi qua gio hen) - xem Booking.cancelForNoShow(). */
    TASKER_NO_SHOW,
    /** Tasker tu huy giua chung (MOVING/ARRIVED/WORKING) vi ly do ca nhan - xem Booking.cancelMidJobByTasker(). */
    TASKER_CANCELLED_MID_JOB
}
