package vn.taskconnect.user.api.dto;

import java.math.BigDecimal;

/**
 * Toa do vi tri da khai bao cua mot Tasker (user_profiles.location_lat/location_lng), dung
 * khi module khac can tu tinh khoang cach toi mot diem khac (vd Task hien khoang cach toi
 * dia diem cong viec o the "Viec cua toi"). Tra ve qua Optional rong cua
 * UserFacade.findOwnLocation() neu Tasker chua khai bao toa do (tai khoan cu, xem Javadoc
 * UserProfile.locationLat).
 */
public record TaskerLocationSummary(
        BigDecimal lat,
        BigDecimal lng
) {
}
