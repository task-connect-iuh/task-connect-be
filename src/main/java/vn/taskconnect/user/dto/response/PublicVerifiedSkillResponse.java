package vn.taskconnect.user.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Mot nhom dich vu da duoc xac minh VERIFIED cua mot Tasker, lo cong khai tren
 * GET /users/{accountId} de nguoi xem ho so (Poster hoac Tasker khac) thay badge "Da xac
 * minh" cho tung nhom dich vu - xem PublicProfileResponse. Tu 2026-11-10 (yeu cau nguoi dung) lo them khoang gia
 * Tasker tu khai cho nhom do (priceMin/priceMax, null khi khong khai) va so nam kinh nghiem (yearsExperience, them 2026-11-10 theo yeu cau nguoi dung) - van khong lo chung chi.
 */
public record PublicVerifiedSkillResponse(
        UUID categoryId,
        String categoryName,
        Instant verifiedAt,
        int yearsExperience,
        Long priceMin,
        Long priceMax
) {
}
