package vn.taskconnect.user.api.dto;

import java.time.Instant;

/**
 * Ket qua ghi nhan 1 vi pham cua Tasker qua UserFacade.recordViolation() (V152, 2026-12-17) - goi
 * tu BookingFacadeImpl khi huy booking vi khong den gio hen hoac Tasker tu huy giua chung. sanctioned
 * = true neu day la vi pham thu 2 tro di trong vong 1 thang (khoa 3 ngay); sanctionedUntil la gia
 * tri sau cung tren ho so (co the khac now + 3 ngay neu dang co che tai dai hon tu truoc, xem
 * Javadoc UserProfile.recordViolation()). sanctionedUntil null khi sanctioned = false.
 */
public record ViolationOutcome(
        boolean sanctioned,
        Instant sanctionedUntil
) {
}
