package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;

/** Kiem tra TaskScheduleGuard (2026-11-13): gio hen phai cach hien tai it nhat task_min_lead_minutes (mac dinh 180), viec qua gio hen khong nhan them. */
class TaskScheduleGuardTest {

    private static final Instant NOW = Instant.parse("2026-11-14T02:00:00Z");

    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final TaskScheduleGuard guard = new TaskScheduleGuard(adminFacade);

    /** Dung tham so 180 phut (3 gio) nhu mac dinh V114. */
    private void leadThreeHours() {
        when(adminFacade.getTaskMinLeadMinutes()).thenReturn(180L);
    }

    /** Gio hen dung bang moc toi thieu (now + 3h) thi hop le; som hon 1 giay la bi tu choi, kem thong bao "3 giờ". */
    @Test
    void should_acceptExactLeadAndRejectSooner_when_checkingLeadTime() {
        leadThreeHours();

        assertThatCode(() -> guard.requireLeadTime(NOW.plusSeconds(3 * 3600), NOW)).doesNotThrowAnyException();
        assertThatThrownBy(() -> guard.requireLeadTime(NOW.plusSeconds(3 * 3600 - 1), NOW))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.errorCode()).isEqualTo(ErrorCode.SCHEDULED_AT_TOO_SOON);
                    assertThat(ex.getMessage()).contains("3 giờ");
                });
    }

    /** Gio hen da qua (viec dang qua han) cung bi chan khi chon Tasker. */
    @Test
    void should_rejectPastScheduledAt_when_checkingLeadTime() {
        leadThreeHours();

        assertThatThrownBy(() -> guard.requireLeadTime(NOW.minusSeconds(60), NOW))
                .isInstanceOf(BusinessException.class);
    }

    /** Gio hen null (thoa thuan gio) khong bi rang buoc o guard nay - viec chon Tasker chan rieng bang MISSING_SCHEDULED_AT. */
    @Test
    void should_allowNullScheduledAt_when_checkingLeadTime() {
        assertThatCode(() -> guard.requireLeadTime(null, NOW)).doesNotThrowAnyException();
    }

    /** Viec da toi/qua gio hen khong nhan them ung tuyen (TASK_OVERDUE); chua toi gio hoac khong co gio thi qua. */
    @Test
    void should_rejectOverdue_when_scheduledAtNotAfterNow() {
        assertThatThrownBy(() -> guard.requireNotOverdue(NOW, NOW)).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.TASK_OVERDUE));
        assertThatCode(() -> guard.requireNotOverdue(NOW.plusSeconds(1), NOW)).doesNotThrowAnyException();
        assertThatCode(() -> guard.requireNotOverdue(null, NOW)).doesNotThrowAnyException();
    }
}
