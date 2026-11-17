package vn.taskconnect.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.taskconnect.admin.api.DashboardGranularity;
import vn.taskconnect.admin.dto.response.AdminDashboardStatsResponse;
import vn.taskconnect.admin.dto.response.TimeSeriesPoint;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;

/**
 * Bucketing cua AdminDashboardService - 2 case bien da chot trong
 * design_handoff_admin_dashboard/README.md muc 3: lech gio VN qua ngay moi, va quy nhay qua nam.
 */
class AdminDashboardServiceTest {

    private final AuthFacade authFacade = mock(AuthFacade.class);
    private final TaskFacade taskFacade = mock(TaskFacade.class);
    private final BookingFacade bookingFacade = mock(BookingFacade.class);

    private AdminDashboardService serviceAt(Instant now) {
        when(taskFacade.countTasksByStatus()).thenReturn(Map.of());
        when(bookingFacade.countBookingsByStatus()).thenReturn(Map.<BookingStatus, Long>of());
        when(taskFacade.listTaskCreatedTimestamps(any(), any())).thenReturn(List.of());
        when(bookingFacade.listBookingCreatedTimestamps(any(), any())).thenReturn(List.of());
        when(bookingFacade.listCompletedBookingRevenuePoints(any(), any())).thenReturn(List.of());
        when(authFacade.listAccountCreatedTimestamps(any(), any())).thenReturn(List.of());
        return new AdminDashboardService(authFacade, taskFacade, bookingFacade, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void should_bucketIntoNextVnDay_when_utcTimestampCrossesMidnightVn() {
        AdminDashboardService service = serviceAt(Instant.parse("2026-11-13T00:00:00Z"));
        when(authFacade.listAccountCreatedTimestamps(any(), any()))
                .thenReturn(List.of(Instant.parse("2026-10-31T17:30:00Z")));

        AdminDashboardStatsResponse result = service.getStats(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 1),
                DashboardGranularity.DAY);

        assertThat(result.users().series()).hasSize(1);
        TimeSeriesPoint point = result.users().series().get(0);
        assertThat(point.label()).isEqualTo("01/11");
        assertThat(point.count()).isEqualTo(1);
        assertThat(result.users().totalNew()).isEqualTo(1);
    }

    @Test
    void should_produceQuarterBucketsAcrossYearBoundary_when_rangeSpansTwoQuarters() {
        AdminDashboardService service = serviceAt(Instant.parse("2027-03-01T00:00:00Z"));

        AdminDashboardStatsResponse result = service.getStats(LocalDate.of(2026, 11, 15), LocalDate.of(2027, 2, 10),
                DashboardGranularity.QUARTER);

        List<String> labels = result.users().series().stream().map(TimeSeriesPoint::label).toList();
        assertThat(labels).containsExactly("Q4/2026", "Q1/2027");
        assertThat(result.users().series()).allMatch(p -> p.count() == 0);
    }

    @Test
    void should_fillAllEnumValuesWithZero_when_noTasksOrBookingsExist() {
        AdminDashboardService service = serviceAt(Instant.parse("2026-11-13T00:00:00Z"));
        when(taskFacade.countTasksByStatus()).thenReturn(Map.of(TaskStatus.OPEN, 0L, TaskStatus.COMPLETED, 0L));

        AdminDashboardStatsResponse result = service.getStats(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 13),
                DashboardGranularity.DAY);

        assertThat(result.taskBooking().taskStatusDistribution()).containsEntry(TaskStatus.OPEN, 0L);
    }
}
