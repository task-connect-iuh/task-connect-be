package vn.taskconnect.task.dto.response;

/**
 * Trang thai thanh toan THAT cua 1 booking - dung cho FE (PostAssignmentFlow.tsx) tick rieng
 * buoc "Thanh toan" TRUOC buoc "Danh gia" (bao cao nguoi dung 2026-11-10), khong con gop chung 2
 * buoc nay vao cung 1 thoi diem nhu truoc. {@code settled} true khi: FULL_ESCROW - payout cho
 * Tasker da COMPLETED qua PayOS (PaymentWithdrawReconciliationJob xac nhan, poll dinh ky - PayOS
 * khong co webhook payout that); FEE_ONLY_ESCROW - nghia vu phi nen tang da PAID (webhook PayOS
 * that). {@code withdrawStatus}/{@code feeObligationStatus} la chuoi ten enum tho (PENDING/
 * PROCESSING/COMPLETED/FAILED hoac PENDING/OVERDUE/PAID) de FE hien thong diep phu hop - CHI 1
 * trong 2 truong khac null tuy paymentMethod cua booking.
 */
public record BookingPayoutStatusResponse(
        boolean settled,
        String withdrawStatus,
        String feeObligationStatus
) {
}
