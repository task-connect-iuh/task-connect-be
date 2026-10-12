package vn.taskconnect.payment.api.dto;

import java.util.UUID;

/**
 * So du vi hien tai cua 1 tai khoan (chi Tasker dung - tien da giai ngan, chua rut). balance = 0
 * neu tai khoan chua tung co vi (chua lazy-create, xem PaymentFacadeImpl.findWallet() - KHONG
 * tao ban ghi moi chi vi mot lenh doc).
 */
public record WalletSummary(
        UUID accountId,
        long balance
) {
}
