package vn.taskconnect.task.dto.response;

import java.util.UUID;

/**
 * Toa do tool thieu de FE dieu huong dung trang (Checkpoint 10, bu khoang trong landing page
 * PayOS redirect ve sau khi thanh toan) - PayOS chi gui kem {@code bookingId} trong returnUrl/
 * cancelUrl (xem PaymentFacadeImpl), khong biet gi ve taskId/applicationId cua TaskConnect, nen
 * FE can 1 buoc tra nguoc bookingId -> taskId/applicationId truoc khi dieu huong ve dung
 * ThanhToanTamGiuPage.tsx.
 */
public record BookingRedirectResponse(
        UUID taskId,
        UUID applicationId
) {
}
