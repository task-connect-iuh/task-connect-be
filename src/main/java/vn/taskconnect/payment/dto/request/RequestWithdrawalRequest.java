package vn.taskconnect.payment.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Du lieu tao 1 yeu cau rut tien, dung cho POST /payment/withdrawals (chi Tasker).
 * idempotencyKey do client tu sinh (vd UUID) va GIU NGUYEN khi goi lai do mat mang/timeout -
 * goi lai dung key tra ve ket qua cua lan dau, khong tru tien lan 2, xem
 * PaymentFacade.requestWithdrawal().
 */
public record RequestWithdrawalRequest(
        @NotNull UUID bankAccountId,
        @Min(value = 1, message = "Số tiền rút phải lớn hơn 0.") long amount,
        @NotBlank String idempotencyKey
) {
}
