package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.taskconnect.admin.api.AdminFacade;

/** Kiem tra TaskUrgencyPolicy (2026-11-15): viec gap = hen cung ngay Viet Nam voi luc dang, hoac cach luc dang khong qua 6 gio. */
class TaskUrgencyPolicyTest {

    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final TaskUrgencyPolicy policy = new TaskUrgencyPolicy(adminFacade);

    /** Dat cua so gap 6 gio nhu mac dinh V115. */
    private void windowSixHours() {
        when(adminFacade.getTaskUrgentWindowHours()).thenReturn(6L);
    }

    // Vi du cua nguoi dung: dang 8h sang, hen 20h toi cung ngay (gio Viet Nam) van la viec gap du cach 12 gio.
    @Test
    void should_beUrgent_when_scheduledLaterTheSameVietnamDay() {
        windowSixHours();
        Instant posted = Instant.parse("2026-11-16T01:00:00Z"); // 08:00 gio Viet Nam
        Instant scheduled = Instant.parse("2026-11-16T13:00:00Z"); // 20:00 gio Viet Nam cung ngay

        assertThat(policy.isUrgent(scheduled, posted)).isTrue();
    }

    // Khac ngay nhung cach luc dang <= 6 gio van gap (dang 22h, hen 3h sang hom sau = 5 gio).
    @Test
    void should_beUrgent_when_nextDayButWithinSixHours() {
        windowSixHours();
        Instant posted = Instant.parse("2026-11-16T15:00:00Z"); // 22:00 gio Viet Nam
        Instant scheduled = Instant.parse("2026-11-16T20:00:00Z"); // 03:00 gio Viet Nam ngay hom sau

        assertThat(policy.isUrgent(scheduled, posted)).isTrue();
    }

    // Dung bien 6 gio van gap; 6 gio 1 phut sang ngay khac thi khong.
    @Test
    void should_notBeUrgent_when_nextDayAndBeyondSixHours() {
        windowSixHours();
        Instant posted = Instant.parse("2026-11-16T15:00:00Z"); // 22:00 gio Viet Nam

        assertThat(policy.isUrgent(posted.plusSeconds(6 * 3600), posted)).isTrue();
        assertThat(policy.isUrgent(posted.plusSeconds(6 * 3600 + 60), posted)).isFalse();
    }

    // Hen sang hom sau o xa (khong cung ngay, > 6 gio) la viec thuong; khong co gio hen thi khong gap.
    @Test
    void should_notBeUrgent_when_scheduledDaysAheadOrNull() {
        windowSixHours();
        Instant posted = Instant.parse("2026-11-16T01:00:00Z");

        assertThat(policy.isUrgent(Instant.parse("2026-11-18T02:00:00Z"), posted)).isFalse();
        assertThat(policy.isUrgent(null, posted)).isFalse();
    }

    // Ranh gioi ngay tinh theo gio Viet Nam, KHONG theo UTC: 23h30 VN (16:30Z) va 00h30 VN hom sau (17:30Z) la 2 ngay khac nhau.
    @Test
    void should_useVietnamDayBoundary_when_comparingDays() {
        when(adminFacade.getTaskUrgentWindowHours()).thenReturn(0L); // chi con quy tac "cung ngay"
        Instant posted = Instant.parse("2026-11-16T16:30:00Z"); // 23:30 gio Viet Nam 16/11

        assertThat(policy.isUrgent(Instant.parse("2026-11-16T16:50:00Z"), posted)).isTrue(); // 23:50 cung ngay VN
        assertThat(policy.isUrgent(Instant.parse("2026-11-16T17:30:00Z"), posted)).isFalse(); // 00:30 17/11 VN
    }
}
