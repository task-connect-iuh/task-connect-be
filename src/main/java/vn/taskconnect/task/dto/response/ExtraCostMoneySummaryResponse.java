package vn.taskconnect.task.dto.response;

import java.time.Instant;
import java.util.List;
import vn.taskconnect.booking.api.PaymentMethod;

/**
 * Toan bo buc tranh tien cua 1 application sau khi ASSIGNED: chi phi chot ban dau + cac batch
 * phat sinh da CONFIRMED (gia thuc te) + batch dang cho duyet/cho confirm (neu co) + so sanh voi
 * so dang tam giu that - dung cho man hinh "Tien cua viec nay" trong chat va TaskDetailDialog.
 * CHI co y nghia day du khi paymentMethod = FULL_ESCROW (xem TaskExtraCostService) - FE an han
 * nut "Chi phi phat sinh" khi FEE_ONLY_ESCROW, nhung API nay van tra ve duoc (cac list luon rong)
 * de FE co the hien thi phan "Khi giai ngan" don gian cho PA2 neu can. checkoutUrl (tich hop PayOS
 * thuc) khac null khi dang co 1 phien "Nap" cho thanh toan - FE hien QR, held_amount CHUA tang
 * cho den khi webhook PayOS xac nhan. checkoutExpiresAt (bao cao nguoi dung - dem nguoc FE cho
 * man "Nap them" khong bao gio hien du BE da co han 15 phut) - han chot cua phien topup PENDING
 * gan nhat, null cung dieu kien voi checkoutUrl.
 *
 * <p>Doi 2026-10-29 (mo hinh "khoang gia + xac nhan") - confirmedBatches (CONFIRMED, gia thuc te
 * da cong vao requiredTotal) tach khoi approvedBatches (APPROVED, chi duyet KHOANG GIA, dang cho
 * Tasker di mua + confirmPrice(), CHUA cong vao requiredTotal). approvedExtraTotal cu doi ten
 * thanh confirmedExtraTotal cho dung nghia (chi tinh tren confirmedBatches).
 */
public record ExtraCostMoneySummaryResponse(
        long feeBaseAmount,
        PaymentMethod paymentMethod,
        long heldAmount,
        List<ExtraCostBatchResponse> confirmedBatches,
        List<ExtraCostBatchResponse> approvedBatches,
        ExtraCostBatchResponse pendingBatch,
        long confirmedExtraTotal,
        long requiredTotal,
        long deltaNeeded,
        String checkoutUrl,
        Instant checkoutExpiresAt
) {
}
