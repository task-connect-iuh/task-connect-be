package vn.taskconnect.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.taskconnect.support.AbstractIntegrationTest;

/**
 * Chung minh BANG THAT (MariaDB qua Testcontainers, khong mock) rang 2 hang chan race condition
 * them o dot tich hop PayOS thuc THAT SU chan duoc 2 luong ghi dong thoi, khong chi dua vao kiem
 * tra o tang Java (TOCTOU - time-of-check-to-time-of-use, khong du khi 2 request toi gan nhu dong
 * thoi) - xem V76 (pending_escrow_guard), V69 (payment_webhook_events dedupe). 2 luong that su
 * chay song song (CountDownLatch dong bo diem bat dau) ghi vao CUNG 1 hang/khoa UNIQUE - dung 1
 * luong duoc ghi, luong con lai PHAI nhan DataIntegrityViolationException tu chinh DB, khong phai
 * tu code Java tu kiem tra truoc.
 */
class RaceConditionIT extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    /**
     * Mo phong dung tinh huong nguoi dung mo ta: Poster bam "Chon nguoi nay" 2 lan gan nhu dong
     * thoi cho 2 ung vien khac nhau cua CUNG 1 task. Chi UNIQUE(pending_escrow_guard) o V76 moi
     * dam bao duoc dieu nay - kiem tra existsByTaskIdAndStatus() o BookingFacadeImpl chi la
     * "happy path" dep, khong phai hang chan that.
     */
    @Test
    void should_allowOnlyOnePendingEscrowBookingPerTask_when_twoThreadsRaceToInsert() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID posterId = insertAccount(jdbc);
        UUID taskerA = insertAccount(jdbc);
        UUID taskerB = insertAccount(jdbc);
        UUID categoryId = jdbc.queryForObject("SELECT id FROM user_service_categories LIMIT 1", UUID.class);
        UUID taskId = insertTask(jdbc, posterId, categoryId);
        UUID applicationA = insertApplication(jdbc, taskId, taskerA);
        UUID applicationB = insertApplication(jdbc, taskId, taskerB);

        int winners = raceTwoInserts(
                () -> insertPendingEscrowBooking(jdbc, applicationA, taskId, posterId, taskerA),
                () -> insertPendingEscrowBooking(jdbc, applicationB, taskId, posterId, taskerB));

        assertThat(winners).as("chi dung 1 trong 2 luong duoc tao booking PENDING_ESCROW cho cung 1 task")
                .isEqualTo(1);
        Long pendingCountSafe = jdbc.queryForObject(
                "SELECT COUNT(*) FROM booking_bookings WHERE HEX(task_id) = ? AND status = 'PENDING_ESCROW'",
                Long.class, taskId.toString().replace("-", "").toUpperCase());
        assertThat(pendingCountSafe).isEqualTo(1L);
    }

    /** Cung co che dedupe cho payment_webhook_events (V69) - 2 webhook noi dung giong het nhau toi dong thoi. */
    @Test
    void should_allowOnlyOneWebhookEventRow_when_twoThreadsRaceToInsertSameDedupeKey() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String orderCode = "race-order-" + UUID.randomUUID();
        String payloadHash = "race-hash-" + UUID.randomUUID();

        int winners = raceTwoInserts(
                () -> insertWebhookEvent(jdbc, orderCode, payloadHash),
                () -> insertWebhookEvent(jdbc, orderCode, payloadHash));

        assertThat(winners).as("chi dung 1 trong 2 webhook trung lap duoc ghi nhan").isEqualTo(1);
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE order_code = ? AND payload_hash = ?",
                Long.class, orderCode, payloadHash);
        assertThat(count).isEqualTo(1L);
    }

    /**
     * Chay 2 task gan nhu dong thoi (CountDownLatch dong bo diem xuat phat, khong phai chi goi
     * tuan tu) - dem so task THANH CONG (khong nem DataIntegrityViolationException). Task thua
     * PHAI nhan dung loai loi nay, khong phai loi khac (vd FK sai do setup test).
     */
    private int raceTwoInserts(Callable<Void> first, Callable<Void> second) throws Exception {
        CountDownLatch startLine = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger successCount = new AtomicInteger();
        try {
            List<Future<?>> futures = List.of(
                    pool.submit(() -> runAtStartSignal(startLine, first, successCount)),
                    pool.submit(() -> runAtStartSignal(startLine, second, successCount)));
            startLine.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        return successCount.get();
    }

    private void runAtStartSignal(CountDownLatch startLine, Callable<Void> task, AtomicInteger successCount) {
        try {
            startLine.await(5, TimeUnit.SECONDS);
            task.call();
            successCount.incrementAndGet();
        } catch (DataIntegrityViolationException expected) {
            // Luong thua cuoc UNIQUE constraint - KET QUA MONG DOI, khong phai loi test.
        } catch (Exception e) {
            throw new RuntimeException("Loi khong mong doi trong luong race (co the do setup test sai)", e);
        }
    }

    private Void insertPendingEscrowBooking(JdbcTemplate jdbc, UUID applicationId, UUID taskId, UUID posterId,
            UUID taskerId) {
        jdbc.update("INSERT INTO booking_bookings "
                        + "(id, application_id, task_id, poster_id, tasker_id, fee_base_amount, status, created_at, updated_at) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), 500000, 'PENDING_ESCROW', NOW(3), NOW(3))",
                UUID.randomUUID().toString(), applicationId.toString(), taskId.toString(), posterId.toString(),
                taskerId.toString());
        return null;
    }

    private Void insertWebhookEvent(JdbcTemplate jdbc, String orderCode, String payloadHash) {
        jdbc.update("INSERT INTO payment_webhook_events (id, provider, order_code, payload_hash, received_at) "
                        + "VALUES (UUID_TO_BIN(?), 'PAYOS', ?, ?, NOW(3))",
                UUID.randomUUID().toString(), orderCode, payloadHash);
        return null;
    }

    private UUID insertAccount(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_accounts (id, email, password_hash, status, created_at, updated_at) "
                        + "VALUES (UUID_TO_BIN(?), ?, 'x', 'ACTIVE', NOW(3), NOW(3))",
                id.toString(), "race-" + id + "@test.local");
        return id;
    }

    private UUID insertTask(JdbcTemplate jdbc, UUID posterId, UUID categoryId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO task_tasks "
                        + "(id, poster_id, category_id, title, description, address_text, lat, lng, status, created_at, updated_at) "
                        + "VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), 'Race test task', 'desc', 'addr', 10.7, 106.7, 'OPEN', NOW(3), NOW(3))",
                id.toString(), posterId.toString(), categoryId.toString());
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
}
