package vn.taskconnect.booking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 1 booking COMPLETED trong khoang thoi gian loc - dung boi AdminDashboardService de tinh lai
 * doanh thu phi nen tang (phi khong luu san tren Booking, xem Javadoc
 * BookingFacade.listCompletedBookingRevenuePoints()). Admin layer tu nhan
 * {@code feeBaseAmount x platformFeeRate}, lam tron XUONG, TUNG booking roi moi cong tong - dung
 * cong thuc BookingFacadeImpl.confirmCompletion().
 */
public record BookingRevenuePoint(Instant completedAt, long feeBaseAmount, BigDecimal platformFeeRate) {
}
