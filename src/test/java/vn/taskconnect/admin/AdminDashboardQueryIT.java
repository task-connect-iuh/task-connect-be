package vn.taskconnect.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingRevenuePoint;
import vn.taskconnect.support.AbstractIntegrationTest;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;

/**
 * Query THAT tren MariaDB (khong mock, khong H2 - rule 40) cho cac method facade moi phuc vu
 * trang Tong quan Admin: dam bao group-by status tra du enum (ke ca 0) va loc theo khoang thoi
 * gian dung, dung du lieu that trong bang thay vi gia lap o tang Java.
 */
class AdminDashboardQueryIT extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private AuthFacade authFacade;
    @Autowired
    private TaskFacade taskFacade;
    @Autowired
    private BookingFacade bookingFacade;

    @Test
    void should_countAllTaskStatusesIncludingZero_when_onlyOpenTasksExist() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID posterId = insertAccount(jdbc, Instant.parse("2026-11-01T03:00:00Z"));
        UUID categoryId = jdbc.queryForObject("SELECT id FROM user_service_categories LIMIT 1", UUID.class);
        insertTask(jdbc, posterId, categoryId, "OPEN", Instant.parse("2026-11-02T03:00:00Z"));
        insertTask(jdbc, posterId, categoryId, "OPEN", Instant.parse("2026-11-02T04:00:00Z"));

        Map<TaskStatus, Long> distribution = taskFacade.countTasksByStatus();

        assertThat(distribution).containsEntry(TaskStatus.OPEN, 2L);
        assertThat(distribution).containsEntry(TaskStatus.COMPLETED, 0L);
        assertThat(distribution.keySet()).containsExactlyInAnyOrder(TaskStatus.values());
    }

    @Test
    void should_onlyReturnTimestampsWithinRange_when_listingCreatedAccounts() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Instant inside = Instant.parse("2026-11-05T10:00:00Z");
        Instant before = Instant.parse("2026-10-01T10:00:00Z");
        insertAccount(jdbc, inside);
        insertAccount(jdbc, before);

        List<Instant> timestamps = authFacade.listAccountCreatedTimestamps(Instant.parse("2026-11-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(timestamps).contains(inside).doesNotContain(before);
    }

    @Test
    void should_recomputeFeeFromSnapshotRateAndFloorIt_when_bookingIsCompleted() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID posterId = insertAccount(jdbc, Instant.parse("2026-11-01T00:00:00Z"));
        UUID taskerId = insertAccount(jdbc, Instant.parse("2026-11-01T00:00:00Z"));
        UUID categoryId = jdbc.queryForObject("SELECT id FROM user_service_categories LIMIT 1", UUID.class);
        UUID taskId = insertTask(jdbc, posterId, categoryId, "COMPLETED", Instant.parse("2026-11-01T00:00:00Z"));
        UUID applicationId = insertApplication(jdbc, taskId, taskerId);
        Instant completedAt = Instant.parse("2026-11-10T08:00:00Z");
        insertCompletedBooking(jdbc, applicationId, taskId, posterId, taskerId, 100_000L, "0.1500", completedAt);

        Map<BookingStatus, Long> statusDistribution = bookingFacade.countBookingsByStatus();
        List<BookingRevenuePoint> revenuePoints = bookingFacade.listCompletedBookingRevenuePoints(
                Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(statusDistribution).containsEntry(BookingStatus.COMPLETED, 1L);
        assertThat(statusDistribution.keySet()).containsExactlyInAnyOrder(BookingStatus.values());
        assertThat(revenuePoints).hasSize(1);
        BookingRevenuePoint point = revenuePoints.get(0);
        assertThat(point.completedAt()).isEqualTo(completedAt);
        assertThat(point.feeBaseAmount()).isEqualTo(100_000L);
        assertThat(point.platformFeeRate()).isEqualByComparingTo("0.1500");
    }

    private UUID insertAccount(JdbcTemplate jdbc, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_accounts (id, email, password_hash, status, created_at, updated_at) "
                        + "VALUES (UUID_TO_BIN(?), ?, 'x', 'ACTIVE', ?, ?)",
                id.toString(), "dash-" + id + "@test.local", createdAt, createdAt);
        return id;
    }

    private UUID insertTask(JdbcTemplate jdbc, UUID posterId, UUID categoryId, String status, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO task_tasks "
                        + "(id, poster_id, category_id, title, description, address_text, lat, lng, status, created_at, updated_at) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), 'Dash test task', 'desc', 'addr', 10.7, 106.7, ?, ?, ?)",
                id.toString(), posterId.toString(), categoryId.toString(), status, createdAt, createdAt);
        return id;
    }

    private UUID insertApplication(JdbcTemplate jdbc, UUID taskId, UUID taskerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO task_applications "
                        + "(id, task_id, tasker_id, proposed_arrival_text, status, created_at) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), 'Hom nay', 'PENDING', NOW(3))",
                id.toString(), taskId.toString(), taskerId.toString());
        return id;
    }

    private void insertCompletedBooking(JdbcTemplate jdbc, UUID applicationId, UUID taskId, UUID posterId,
            UUID taskerId, long feeBaseAmount, String platformFeeRate, Instant completedAt) {
        jdbc.update("INSERT INTO booking_bookings "
                        + "(id, application_id, task_id, poster_id, tasker_id, fee_base_amount, payment_method, "
                        + "platform_fee_rate, booking_cancellation_window_hours, status, created_at, updated_at, completed_at) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, 'FULL_ESCROW', ?, 2, "
                        + "'COMPLETED', ?, ?, ?)",
                UUID.randomUUID().toString(), applicationId.toString(), taskId.toString(), posterId.toString(),
                taskerId.toString(), feeBaseAmount, platformFeeRate, completedAt, completedAt, completedAt);
    }
}
