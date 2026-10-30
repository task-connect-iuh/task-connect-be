package vn.taskconnect.task.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/**
 * Yeu cau Tasker xac nhan gia THUC TE sau khi mua cho 1 batch dang APPROVED - dung cho
 * POST .../extra-costs/{batchId}/confirm-price (yeu cau nguoi dung 2026-10-29). Phai kem du tat
 * ca item cua batch (TaskExtraCostService.confirmPrice() validate so luong khop va tung
 * actualAmount nam trong [minAmount, maxAmount] da duyet).
 */
public record ConfirmExtraCostPriceRequest(@NotEmpty @Valid List<ConfirmedItemPrice> items) {

    public record ConfirmedItemPrice(
            @NotNull UUID itemId,
            @Min(value = 10_000, message = "Số tiền mỗi khoản phải từ 10.000 đ trở lên.")
            @Max(value = 10_000_000, message = "Số tiền mỗi khoản không được vượt quá 10.000.000 đ.")
            long actualAmount,
            @NotBlank(message = "Ảnh hoá đơn/vật phẩm thực tế bắt buộc khi xác nhận giá.") String receiptPhotoUrl) {
    }
}
