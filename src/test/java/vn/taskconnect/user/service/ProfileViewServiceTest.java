package vn.taskconnect.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.user.dto.response.ProfileViewStatsResponse;
import vn.taskconnect.user.entity.UserProfileView;
import vn.taskconnect.user.repository.UserProfileViewRepository;

/** Kiem tra ghi nhan va dem luot xem ho so cong khai (2026-11-11). */
class ProfileViewServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-11T03:00:00Z");

    private final UserProfileViewRepository repository = mock(UserProfileViewRepository.class);
    private final ProfileViewService service = new ProfileViewService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

    /** Tai khoan khac mo ho so: ghi 1 luot. */
    @Test
    void should_saveOneView_when_viewerIsAnotherAccount() {
        UUID owner = UUID.randomUUID();
        UUID viewer = UUID.randomUUID();

        service.recordView(owner, viewer);

        verify(repository).save(any(UserProfileView.class));
    }

    /** Tu xem ho so cua chinh minh khong tinh luot. */
    @Test
    void should_notSave_when_ownerViewsOwnProfile() {
        UUID owner = UUID.randomUUID();

        service.recordView(owner, owner);

        verify(repository, never()).save(any(UserProfileView.class));
    }

    /** Mac dinh dem 30 ngay qua: moc bat dau = bay gio tru 30 ngay. */
    @Test
    void should_countLast30DaysByDefault() {
        UUID owner = UUID.randomUUID();
        when(repository.countByProfileAccountIdAndViewedAtGreaterThanEqual(eq(owner), eq(NOW.minusSeconds(30L * 24 * 3600))))
                .thenReturn(12L);

        ProfileViewStatsResponse stats = service.getViewStats(owner, null);

        assertThat(stats.days()).isEqualTo(30);
        assertThat(stats.viewCount()).isEqualTo(12L);
    }

    /** Cua so qua lon bi kep ve 90 ngay. */
    @Test
    void should_clampWindowTo90Days() {
        assertThat(service.getViewStats(UUID.randomUUID(), 9999).days()).isEqualTo(90);
    }
}
