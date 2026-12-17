package vn.taskconnect.booking.api.dto;

import java.time.Instant;
import java.util.UUID;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.CancellationReason;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.payment.api.EscrowHoldStatus;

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
 * complaintDeadlineAt them (snapshot han khieu nai) - chot luc confirmCompletion() theo
 * AdminFacade.getComplaintWindowHours() tai thoi diem do, ComplaintFacadeImpl.fileComplaint()
 * doc truc tiep cot nay thay vi tinh lai tu tham so hien tai (xem
 * design_handoff_system_parameters/README.md muc 2.3). Null neu COMPLETED truoc khi co cot nay
 * va chua backfill.
 *
 * <p>escrowStatus them 2026-11-14 (bao cao nguoi dung) - trang thai THAT cua escrow hold, can de
 * phan biet 2 loai booking CANCELLED ma status mot minh khong noi duoc: (a) escrow het han, Poster
 * KHONG he bi tru tien (hold FAILED) va (b) Poster huy lich hen mot booking da tra tien, tien dang
 * duoc hoan ve (hold REFUNDED). FE truoc day coi moi CANCELLED la loai (a) va hien "Ban chua bi
 * tru tien" cho ca loai (b) - noi sai ve tien that. Chi tra cuu khi booking PENDING_ESCROW hoac
 * CANCELLED (2 trang thai FE can phan biet), con lai de null de khong them truy van vo ich.
 *
 * <p>reviewWindowEndsAt them 2026-11-09 (cua so danh gia, quyet dinh nguoi dung) - han chot gui danh gia =
 * completedAt + admin review_window_days, null khi booking chua COMPLETED. Booking tinh san de module Review
 * khong phai phu thuoc them module Admin.
 *
 * <p>refundCompletedAt them 2026-11-26 (vang loi hoan tien khi Poster huy booking) - khac null khi
 * escrowStatus=REFUNDED VA EscrowRefundPayoutJob da doi chieu PayOS xac nhan chi tien hoan xong (xem
 * Javadoc EscrowRefundPayoutJob/PaymentFacadeImpl.payoutEscrowRefund()). Truoc day FE chi biet
 * "dang hoan tien" vo thoi han vi job chi goi PayOS 1 lan roi khong bao gio kiem tra lai ket qua.
 * Null trong moi truong hop khac (bao gom REFUNDED nhung chua doi chieu xong).
 *
 * <p>cancellationReason them V152 (2026-12-17) - ly do huy, chi khac null khi status = CANCELLED
 * (xem Javadoc CancellationReason). Dung de FE phan biet 4 ly do huy khac nhau, bao gom ca luong
 * FEE_ONLY_ESCROW (khong co escrowStatus de suy ra nhu FULL_ESCROW).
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
        EscrowHoldStatus escrowStatus,
        Instant completedAt,
        Instant complaintDeadlineAt,
        // Them 2026-11-09 (lam lai khong hoan tien) - xem Javadoc Booking.startRework()/submitRework().
        Instant reworkDueAt,
        Instant reworkSubmittedAt,
        Instant reworkReviewDueAt,
        int reworkCount,
        Instant reviewWindowEndsAt,
        Instant refundCompletedAt,
        CancellationReason cancellationReason
) {
}
