package vn.taskconnect.task.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * 1 khoan trong form "Chi phi phat sinh" Tasker dang - ten khoan bat buoc, KHOANG GIA (minAmount/
 * maxAmount) bat buoc, anh tuy chon (publicUrl tra ve tu POST .../extra-cost-images/upload-url).
 * Doi tu "gia chinh xac" (amount) sang khoang gia (yeu cau nguoi dung 2026-10-29) - Tasker chua
 * biet gia dung luc dang, Poster duyet khoang nay truoc, Tasker di mua roi confirm gia thuc te
 * sau (xem TaskExtraCostService.confirmPrice()). Nguong 10.000 d - 10.000.000 d moi khoan chot
 * cung nguoi dung 2026-10-03, cung kieu @Min/@Max voi budgetAmount tren CreateTaskRequest.java.
 */
public record ExtraCostItemInput(
        @NotBlank String name,
        @Min(value = 10_000, message = "Số tiền mỗi khoản phải từ 10.000 đ trở lên.")
        @Max(value = 10_000_000, message = "Số tiền mỗi khoản không được vượt quá 10.000.000 đ.")
        long minAmount,
        @Min(value = 10_000, message = "Số tiền mỗi khoản phải từ 10.000 đ trở lên.")
        @Max(value = 10_000_000, message = "Số tiền mỗi khoản không được vượt quá 10.000.000 đ.")
        long maxAmount,
        String photoUrl) {

    @AssertTrue(message = "Giá tối đa phải lớn hơn hoặc bằng giá tối thiểu.")
    public boolean isRangeValid() {
        return maxAmount >= minAmount;
    }
}
