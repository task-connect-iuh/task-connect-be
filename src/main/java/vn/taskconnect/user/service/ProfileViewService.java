package vn.taskconnect.user.service;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.user.dto.response.ProfileViewStatsResponse;
import vn.taskconnect.user.entity.UserProfileView;
import vn.taskconnect.user.repository.UserProfileViewRepository;

/**
 * Ghi nhan va dem luot xem ho so cong khai (yeu cau nguoi dung 2026-11-11): moi lan MOT TAI KHOAN KHAC mo ho so cong
 * khai thi tinh 1 luot (khong loai trung theo nguoi xem), tu xem ho so cua chinh minh khong tinh. Tach khoi
 * UserProfileService de viec dem khong dinh vao luong doc ho so.
 */
@Service
public class ProfileViewService {

    /** Cua so mac dinh cua "luot xem ho so" - 30 ngay qua, theo yeu cau nguoi dung. */
    public static final int DEFAULT_WINDOW_DAYS = 30;

    private static final int MAX_WINDOW_DAYS = 90;

    private final UserProfileViewRepository viewRepository;
    private final Clock clock;

    public ProfileViewService(UserProfileViewRepository viewRepository, Clock clock) {
        this.viewRepository = viewRepository;
        this.clock = clock;
    }

    /** Ghi 1 luot xem; bo qua khi nguoi xem chinh la chu ho so. Goi SAU khi da doc ho so thanh cong. */
    @Transactional
    public void recordView(UUID profileAccountId, UUID viewerAccountId) {
        if (profileAccountId.equals(viewerAccountId)) {
            return;
        }
        viewRepository.save(new UserProfileView(UUID.randomUUID(), profileAccountId, viewerAccountId, clock.instant()));
    }

    /** So luot xem ho so cua tai khoan trong {@code days} ngay qua (kep 1..90, mac dinh 30). */
    @Transactional(readOnly = true)
    public ProfileViewStatsResponse getViewStats(UUID accountId, Integer days) {
        int window = days == null ? DEFAULT_WINDOW_DAYS : Math.max(1, Math.min(days, MAX_WINDOW_DAYS));
        long count = viewRepository.countByProfileAccountIdAndViewedAtGreaterThanEqual(
                accountId, clock.instant().minus(Duration.ofDays(window)));
        return new ProfileViewStatsResponse(window, count);
    }
}
