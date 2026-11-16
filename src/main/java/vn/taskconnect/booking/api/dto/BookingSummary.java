package vn.taskconnect.booking.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;

/**
 * Thong tin toi thieu 1 booking-lite, tra cho module khac qua BookingFacade (vd Chat can biet
 * bookingId de gan vao chat_channels.booking_id). paymentMethod them 2026-10-02 de Chat/Task biet
 * duoc phuong thuc thanh toan da chon luc UC11 (vd dieu kien hien nut "Chi phi phat sinh" chi khi
 * FULL_ESCROW, xem Javadoc PaymentMethod). platformFee/taskerNetAmount them 2026-10-07 - CHI
 * khac null tren ket qua tra ve cua confirmCompletion() (giai ngan vua thanh cong ngay luc do),
 * moi method khac (startMoving/reportCompleted/...) luon tra null cho 2 truong nay vi khong co
 * gi de tinh. heldAt/releasedAt them 2026-10-28 (khoi "Thong ke" o Tong quan can NGAY CU THE): heldAt =
 * luc tam giu tien (booking tao cung transaction voi PaymentFacade.holdInitial), releasedAt = luc
 * giai ngan that (Booking.completedAt, null khi chua COMPLETED).
 * escrowExpiresAt them (bao cao nguoi dung - dem nguoc FE dang uoc luong sai tu
 * application.respondedAt, UC11 "Chon nguoi nay" khong doi respondedAt nen dem nguoc khong bao
 * gio hien) - han chot that cua escrow hold PENDING lien quan, null neu booking khong con
 * PENDING_ESCROW (da HELD/CANCELLED/...) hoac la FEE_ONLY_ESCROW (khong co hold).
 * reviewWindowEndsAt them 2026-11-09 (cua so danh gia, quyet dinh nguoi dung) - han chot gui danh gia =
 * completedAt + admin review_window_days, null khi booking chua COMPLETED. Booking tinh san de module Review
 * khong phai phu thuoc them module Admin.
 */
public record BookingSummary(
        UUID id,
        UUID applicationId,
        UUID taskId,
        UUID posterId,
        UUID taskerId,
        long feeBaseAmount,
        PaymentMethod paymentMethod,
        BookingStatus status,
        Instant scheduledAt,
        Long platformFee,
        Long taskerNetAmount,
        Instant heldAt,
        Instant releasedAt,
        String checkoutUrl,
        Instant escrowExpiresAt,
        Instant reviewWindowEndsAt
) {
}
