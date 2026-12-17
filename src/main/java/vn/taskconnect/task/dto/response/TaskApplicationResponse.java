package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.CancellationReason;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;

/**
 * Mot don ung tuyen nhin tu phia Poster (danh sach ung vien cua 1 cong viec), dung cho
 * GET /api/v1/tasks/{taskId}/applications. initiatedBy/expiresAt them tu Round B5 de Poster
 * thay duoc loi moi minh da gui (INVITED) va han het han cua no. agreedPriceAmount/
 * pendingProposalAmount them cho man "Ung vien & chot gia" (Round F2 FE) - doc tu
 * task_price_history (module nay so huu) + ChatFacade.hasPendingProposal (Chat moi biet 1 dong
 * NULL con la de xuat dang cho hay la tan du cua 1 lan Tu choi/Thu hoi truoc do, xem
 * TaskApplicationService.priceSnapshotFor). Ca 2 deu co the null (chua tung co de xuat nao/
 * khong co de xuat nao dang cho). hasBooking them (2026-09-28) - don UNG VIEN THANG cua UC11
 * "Chon nguoi nay" GIU NGUYEN status=PENDING (xem Javadoc TaskApplicationService.confirm()), nen
 * FE khong the dua vao status de biet don nao da duoc chon; hasBooking (tu
 * BookingFacade.findByApplicationId) moi la tin hieu dung, dung de an nut "Chon nguoi
 * nay"/"Tu choi" va doi badge trang thai cho ung vien da duoc chon. pendingProposalProposedBy
 * them cho man "Ung vien & chot gia" (yeu cau nguoi dung) - chi khac null khi pendingProposalAmount
 * khac null, cho biet Tasker hay Poster la nguoi tao de xuat dang cho de FE doi nhan/thong bao
 * cho dung chieu. CHI de hien thi - Dong y/Tu choi de xuat van chi lam duoc trong khung chat
 * (PriceProposalCard.tsx), khong phai tren man hinh nay. bookingStatus them (2026-10-05, vong
 * doi hoan tat) - null khi hasBooking=false, nguoc lai la trang thai THAT cua booking
 * (CONFIRMED/AWAITING_CONFIRMATION/COMPLETED) de FE biet dang o buoc nao ma khong can tu quan
 * ly state cuc bo (xem PostAssignmentFlow.tsx). events them (2026-10-06, yeu cau nguoi dung) -
 * lich su cac moc dang chu y cua don nay (CREATED/WITHDRAWN/TIME_RECONFIRMED/
 * PRICE_PROPOSAL_ACCEPTED, xem TaskApplicationEventResponse), theo thu tu thoi gian tang dan, FE
 * tu suy ra banner thong bao nao dang hien tren the ung vien tu danh sach nay. escrowExpiresAt
 * them (bao cao nguoi dung - FE tung tu uoc luong han chot tu respondedAt, nhung UC11 "Chon
 * nguoi nay" khong doi respondedAt nen dem nguoc khong bao gio hien) - han chot that cua escrow
 * hold khi bookingStatus = PENDING_ESCROW, null moi truong hop khac (xem BookingSummary.escrowExpiresAt).
 * bookingId them (module Khieu nai, Poster can bookingId de goi ComplaintFacade.fileComplaint() -
 * truoc gio chi co hasBooking/bookingStatus, khong co id that) - cung lay tu Optional<BookingSummary>
 * da duoc resolve san trong toApplicationResponse(), null khi hasBooking=false. bookingCompletedAt
 * them cung luc - moc Poster "Xac nhan hoan tat" (BookingSummary.completedAt), de FE tinh dem
 * nguoc 72h cua so mo khieu nai (TaskDetailPage.tsx) ma khong phai doan tu task.updatedAt (truong
 * do bi ghi de boi cac thay doi khac sau COMPLETED). paymentMethod them (module Khieu nai,
 * 2026-11-09) - lay thang tu BookingSummary.paymentMethod (da co san tu 2026-10-02, chi chua
 * tung duoc expose qua DTO nay), null khi hasBooking=false. FE dung de tinh dung ty le chia hoan
 * tien 92/8 (FULL_ESCROW) hay Tasker tra lai toan bo (FEE_ONLY_ESCROW) o man khieu nai - truoc
 * khi co field nay FE luon doc undefined/null va mac dinh coi nhu FULL_ESCROW, sai voi booking
 * FEE_ONLY_ESCROW (nguoi dung bao loi 2026-11-09). escrowStatus them (bao cao nguoi dung
 * 2026-11-14) - trang thai THAT cua escrow hold, lay thang tu BookingSummary.escrowStatus. CAN
 * THIET vi bookingStatus = CANCELLED mot minh KHONG phan biet duoc "escrow het han, Poster chua bi
 * tru dong nao" (escrowStatus = FAILED) voi "Poster huy lich hen mot booking da tra tien, tien dang
 * hoan ve" (escrowStatus = REFUNDED) - FE truoc day hien "Ban chua bi tru tien" cho ca 2, noi sai
 * ve tien that. Chi khac null khi bookingStatus la PENDING_ESCROW hoac CANCELLED (xem Javadoc
 * BookingSummary.escrowStatus), va luon null voi FEE_ONLY_ESCROW (luong tien mat khong co hold).
 * refundCompletedAt them (bao cao nguoi dung 2026-11-26) - lay thang tu BookingSummary.refundCompletedAt,
 * khac null khi escrowStatus=REFUNDED VA PayOS da chi tien hoan xong (doi chieu boi EscrowRefundPayoutJob).
 * cancellationReason them (V152, 2026-12-17, quyet dinh nguoi dung) - lay thang tu
 * BookingSummary.cancellationReason, chi khac null khi bookingStatus = CANCELLED. Phan biet ro 4 ly do
 * huy (ESCROW_PAYMENT_EXPIRED/POSTER_CANCELLED/TASKER_NO_SHOW/TASKER_CANCELLED_MID_JOB) de FE hien dung
 * noi dung the "Booking da huy" thay vi gop chung mot cau chung chung.
 */
public record TaskApplicationResponse(
        UUID id,
        UUID taskerId,
        String taskerName,
        String taskerAvatarUrl,
        String proposedArrivalText,
        String message,
        TaskApplicationStatus status,
        TaskApplicationInitiator initiatedBy,
        Instant expiresAt,
        Instant createdAt,
        Instant respondedAt,
        Long agreedPriceAmount,
        Long pendingProposalAmount,
        TaskApplicationInitiator pendingProposalProposedBy,
        boolean hasBooking,
        BookingStatus bookingStatus,
        Instant escrowExpiresAt,
        EscrowHoldStatus escrowStatus,
        List<TaskApplicationEventResponse> events,
        UUID bookingId,
        Instant bookingCompletedAt,
        PaymentMethod paymentMethod,
        // Them 2026-11-09 (rework "lam lai, khong hoan tien") - cung nguon du lieu voi
        // BookingSummary.reworkDueAt/reworkSubmittedAt/reworkReviewDueAt/reworkCount, null/0 khi
        // hasBooking=false hoac booking chua tung vao IN_REWORK.
        Instant reworkDueAt,
        Instant reworkSubmittedAt,
        Instant reworkReviewDueAt,
        int reworkCount,
        Instant refundCompletedAt,
        CancellationReason cancellationReason
) {
}
