package vn.taskconnect.user.repository;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.user.entity.UserProfileView;

/** Luot xem ho so cong khai - xem UserProfileView. */
public interface UserProfileViewRepository extends JpaRepository<UserProfileView, UUID> {

    /** So luot xem ho so cua 1 tai khoan tu thoi diem since tro di - dung index idx_user_profile_views_profile_time (V112). */
    long countByProfileAccountIdAndViewedAtGreaterThanEqual(UUID profileAccountId, Instant since);
}
