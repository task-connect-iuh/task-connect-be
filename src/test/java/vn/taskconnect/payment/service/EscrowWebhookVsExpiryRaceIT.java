package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.support.AbstractIntegrationTest;
import vn.taskconnect.support.PaperDataCsv;

/**
 * Kich ban tranh dung thu 4 cua dot do: webhook PayOS va PaymentEscrowExpiryJob cung ghi DUNG MOT
 * hang {@code payment_escrow_holds} gan nhu dong thoi (webhook den dung luc ban ghi vua qua
 * expiresAt). Day la duong co the lam MAT TIEN THAT duy nhat khong duoc chan boi UNIQUE
 * constraint nao, nen phai do bang BEAN THAT (PaymentWebhookService + PaymentEscrowExpiryJob,
 * MariaDB qua Testcontainers), khong phai mo phong lai cau UPDATE bang SQL tho.
 *
 * <p><b>Lan do thu nhat (truoc khi sua).</b> Ca hai ben chi dua vao khoa lac quan (cot
 * {@code version} them o V75): $20/20$ lan vong quet thang va ket luan FAILED, con luong webhook -
 * luong duy nhat biet tien da ve - nhan OptimisticLockingFailureException va roll back ca
 * transaction (ke ca hang dedupe), khong ghi duoc dong hoan tien nao. Viec cuu tien khi do phu
 * thuoc hoan toan vao viec PayOS co gui lai webhook hay khong.
 *
 * <p><b>Sau khi sua.</b> Moi luong ghi khoa BI QUAN hang hold truoc khi doc trang thai de quyet dinh
 * (xem quy tac khoa o Javadoc PaymentEscrowHoldRepository.findByPayosOrderCodeForUpdate()), nen ke
 * thua thanh TUAN TU va chi con hai ket cuc HOP LE:
 * <ul>
 * <li><b>HELD + 0 dong hoan tien</b> - webhook lay khoa truoc; vong quet cho khoa roi doc lai, thay
 * khong con PENDING nen bo qua.</li>
 * <li><b>FAILED + 1 dong hoan tien</b> - vong quet lay khoa truoc; webhook cho khoa roi doc lai,
 * thay FAILED nen di nhanh {@code handleLatePayment} va ghi nhan tien ve muon de hoan 100%.</li>
 * </ul>
 *
 * <p>Ket cuc BI LOI (phep thu that bai): con PENDING sau khi ca hai ben da chay; vua HELD vua co
 * dong hoan tien (ghi nhan hai lan cho cung mot khoan tien); hon mot dong hoan tien; FAILED ma
 * khong co dong hoan tien nao (dung la cua so mat tien cu); hoac co bat ky dong nao trong
 * {@code payment_unmatched_payments} - hang doi doi soat la luoi cuoi, trong luong nay khong duoc
 * dung den.
 *
 * <p>Chi {@link PayOsClient} duoc thay bang mock - khong de chuyen logic ma de khong goi mang ra
 * ngoai: chu ky webhook luon hop le (phep do nay khong do bao mat chu ky), va doi soat luon tra ve
 * "chua tra" de job di dung nhanh ket luan FAILED - tuc la nhanh DOI DAU THAT SU voi webhook.
 */
class EscrowWebhookVsExpiryRaceIT extends AbstractIntegrationTest {

    private static final int RUNS = 20;
    private static final long AMOUNT = 500_000L;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PaymentWebhookService webhookService;

    @Autowired
    private PaymentEscrowExpiryJob expiryJob;

    @MockitoBean
    private PayOsClient payOsClient;

    @BeforeEach
    void stubPayOs() {
        when(payOsClient.verifyWebhookSignature(any(), anyString())).thenReturn(true);
        when(payOsClient.getPaymentLinkByOrderCode(anyLong())).thenAnswer(invocation -> new PayOsClient.PaymentLink(
                "970436", "0123456789", "TASKCONNECT", AMOUNT, "desc", invocation.getArgument(0),
                "VND", "link-" + invocation.getArgument(0), "CANCELLED", null, "https://pay.test/x", "qr"));
    }

    @Test
    void should_neverLeaveHoldPendingOrDoubleRecordMoney_when_webhookAndExpiryJobRaceOnSameHold() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID categoryId = uuidFromHex(jdbc.queryForObject(
                "SELECT HEX(id) FROM user_service_categories LIMIT 1", String.class));
        List<String> rows = new ArrayList<>();
        int held = 0;
        int failedWithRefund = 0;
        int failedWithoutRefund = 0;

        for (int run = 1; run <= RUNS; run++) {
            UUID posterId = insertAccount(jdbc);
            UUID taskerId = insertAccount(jdbc);
            UUID taskId = insertTask(jdbc, posterId, categoryId);
            UUID applicationId = insertApplication(jdbc, taskId, taskerId);
            UUID bookingId = insertBooking(jdbc, applicationId, taskId, posterId, taskerId);
            long orderCode = nextOrderCode();
            UUID holdId = insertPendingHold(jdbc, bookingId, posterId, taskerId, orderCode,
                    "DATE_SUB(NOW(3), INTERVAL 1 MINUTE)");

            String webhookOutcome = raceWebhookAgainstExpiryJob(orderCode);

            String status = jdbc.queryForObject(
                    "SELECT status FROM payment_escrow_holds WHERE id = UNHEX(REPLACE(?, '-', ''))", String.class,
                    holdId.toString());
            Long refundRows = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM payment_late_payment_refunds WHERE payos_order_code = ?", Long.class,
                    String.valueOf(orderCode));

            Long unmatchedRows = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM payment_unmatched_payments WHERE payos_order_code = ?", Long.class,
                    String.valueOf(orderCode));

            assertThat(status).as("ban ghi tam giu khong duoc con PENDING sau khi ca hai ben da chay (lan %d)", run)
                    .isIn("HELD", "FAILED");
            // Chan sai sot cua chinh phep do: neu webhook bi tu choi tu dau (chu ky, lech so tien)
            // thi khong con "tranh dung" nao de do, va con so o CSV se vo nghia.
            assertThat(webhookOutcome)
                    .as("luong webhook phai di den tan buoc ghi DB, khong duoc dung vi loi dau vao (lan %d)", run)
                    .isEqualTo("ok");
            assertThat(refundRows).as("khong duoc co hon mot dong hoan tien cho cung mot ma don hang (lan %d)", run)
                    .isLessThanOrEqualTo(1L);
            assertThat(unmatchedRows)
                    .as("khoa bi quan phai du de khong phai dung den hang doi doi soat (lan %d)", run)
                    .isZero();
            if ("HELD".equals(status)) {
                assertThat(refundRows)
                        .as("da giu duoc tien thi tuyet doi khong duoc ghi them dong hoan tien (lan %d)", run)
                        .isZero();
                held++;
            } else if (refundRows == 1L) {
                failedWithRefund++;
            } else {
                failedWithoutRefund++;
            }
            rows.add(String.format("%d,%s,%d,%d,%s", run, status, refundRows, unmatchedRows, webhookOutcome));
        }

        assertThat(held + failedWithRefund + failedWithoutRefund).isEqualTo(RUNS);
        // Day la ket luan chinh cua phep do sau khi sua: KHONG con lan nao ket thuc FAILED ma khong
        // co dong hoan tien - tuc la cua so mat tien do duoc o lan do thu nhat da dong.
        assertThat(failedWithoutRefund)
                .as("khong lan nao duoc ket thuc FAILED ma khong ghi dong hoan tien nao").isZero();
        PaperDataCsv.write("escrow-webhook-vs-expiry-race.csv",
                "run,final_status,late_refund_rows,unmatched_rows,webhook_outcome", rows);
        PaperDataCsv.write("escrow-webhook-vs-expiry-race-summary.csv", "outcome,runs",
                List.of("HELD (webhook thang)," + held,
                        "FAILED + 1 dong hoan tien," + failedWithRefund,
                        "FAILED + 0 dong hoan tien (cua so mat tien)," + failedWithoutRefund));
    }

    /**
     * Hai luong that su chay song song (CountDownLatch dong bo diem xuat phat): mot ben la webhook
     * PayOS bao da thu duoc tien, mot ben la vong quet het han. Ca hai ben deu duoc phep "thua"
     * mot cach co kiem soat - bat moi Exception va de phan assert ngoai kia ket luan tren DU LIEU
     * TRONG DB, vi OptimisticLockingFailureException o ben webhook la ket cuc DA DUOC THIET KE
     * (xem Javadoc class), khong phai loi test.
     *
     * @return {@code "ok"} neu luong webhook chay het khong nem gi, nguoc lai la ten loai ngoai le
     *         no nem - can thiet de phan biet "webhook THUA cuoc tranh dung" voi "webhook dung tu
     *         dau vi ly do khac" (hai truong hop nay de lai DAU VET GIONG NHAU trong DB)
     */
    private String raceWebhookAgainstExpiryJob(long orderCode) throws Exception {
        CountDownLatch startLine = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicReference<String> webhookOutcome = new AtomicReference<>("ok");
        try {
            List<Future<?>> futures = List.of(
                    pool.submit(() -> runAtStartSignal(startLine,
                            () -> webhookService.handlePaymentRequestWebhook(webhookPayload(orderCode)),
                            webhookOutcome)),
                    pool.submit(() -> runAtStartSignal(startLine, expiryJob::sweepExpiredHolds,
                            new AtomicReference<>("ok"))));
            startLine.countDown();
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        return webhookOutcome.get();
    }

    private void runAtStartSignal(CountDownLatch startLine, Runnable task, AtomicReference<String> outcome) {
        try {
            startLine.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        try {
            task.run();
        } catch (RuntimeException expected) {
            // Ben thua khoa lac quan nem lai co y (xem Javadoc class) - khong phai loi test.
            outcome.set(expected.getClass().getSimpleName());
        }
    }

    /** Payload webhook PayOS toi gian - chi cac field PaymentWebhookService doc that. */
    private Map<String, Object> webhookPayload(long orderCode) {
        Map<String, Object> data = new HashMap<>();
        data.put("orderCode", orderCode);
        data.put("amount", AMOUNT);
        data.put("counterAccountBankId", "970436");
        data.put("counterAccountNumber", "0123456789");
        data.put("counterAccountName", "NGUYEN VAN A");
        Map<String, Object> payload = new HashMap<>();
        payload.put("code", "00");
        payload.put("success", Boolean.TRUE);
        payload.put("data", data);
        payload.put("signature", "stubbed-signature");
        return payload;
    }

    /**
     * Thu tu thu 2 trong ba thu tu co the xay ra: webhook COMMIT TRUOC, vong quet chay sau. Khong
     * dung sleep de "xep lich" (rule 40 cam Thread.sleep) - goi tuan tu la cach dien dat chinh xac
     * hon cho dung thu tu nay, va tat dinh. Ban ghi duoc tao voi expiresAt o TUONG LAI roi moi doi
     * ve qua khu sau khi webhook xong, de vong quet nen (@Scheduled 15 giay) khong chen vao giua.
     */
    @Test
    void should_keepHeldAndWriteNoRefund_when_webhookCommitsBeforeSweep() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long orderCode = nextOrderCode();
        UUID holdId = newPendingHold(jdbc, orderCode, "DATE_ADD(NOW(3), INTERVAL 10 MINUTE)");

        webhookService.handlePaymentRequestWebhook(webhookPayload(orderCode));

        assertThat(statusOf(jdbc, holdId)).as("webhook den dung han phai giu duoc tien").isEqualTo("HELD");
        jdbc.update("UPDATE payment_escrow_holds SET expires_at = DATE_SUB(NOW(3), INTERVAL 1 MINUTE) "
                + "WHERE id = UNHEX(REPLACE(?, '-', ''))", holdId.toString());

        expiryJob.sweepExpiredHolds();

        assertThat(statusOf(jdbc, holdId)).as("vong quet KHONG duoc huy mot ban ghi da giu duoc tien")
                .isEqualTo("HELD");
        assertThat(lateRefundRows(jdbc, orderCode)).as("khong co tien ve muon nen khong duoc ghi dong hoan tien")
                .isZero();
    }

    /**
     * Thu tu thu 3: vong quet COMMIT TRUOC (ket luan FAILED), webhook den sau - duong "tien ve
     * MUON". Phai ghi DUNG MOT dong hoan tien, va PayOS gui lai webhook (payload khac di chut nen
     * vuot qua dedupe payloadHash) cung khong duoc lam phat sinh dong thu hai.
     */
    @Test
    void should_recordLateRefundExactlyOnce_when_sweepCommitsBeforeWebhook() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long orderCode = nextOrderCode();
        UUID holdId = newPendingHold(jdbc, orderCode, "DATE_SUB(NOW(3), INTERVAL 1 MINUTE)");

        expiryJob.sweepExpiredHolds();

        assertThat(statusOf(jdbc, holdId)).as("het han va PayOS xac nhan chua tra - phai FAILED").isEqualTo("FAILED");

        webhookService.handlePaymentRequestWebhook(webhookPayload(orderCode));

        assertThat(lateRefundRows(jdbc, orderCode)).as("tien ve muon phai duoc ghi nhan de hoan 100%")
                .isEqualTo(1L);

        Map<String, Object> resent = webhookPayload(orderCode);
        resent.put("desc", "PayOS gui lai"); // Doi payload de khac payloadHash, vuot qua lop dedupe.
        webhookService.handlePaymentRequestWebhook(resent);

        assertThat(lateRefundRows(jdbc, orderCode)).as("webhook gui lai khong duoc tao dong hoan tien thu hai")
                .isEqualTo(1L);
    }

    /**
     * Tien ve muon cho hold da FAILED nhung PayOS KHONG gui kem tai khoan nguon: khong hoan tu dong
     * duoc (payment_late_payment_refunds NOT NULL ca hai cot payer_*), nen phai de lai dung mot dong
     * trong hang doi doi soat de Admin hoan tay - truoc V146 cho nay chi ghi log.error.
     */
    @Test
    void should_recordUnmatchedPayment_when_lateMoneyArrivesWithoutPayerAccount() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long orderCode = nextOrderCode();
        newPendingHold(jdbc, orderCode, "DATE_SUB(NOW(3), INTERVAL 1 MINUTE)");
        expiryJob.sweepExpiredHolds();

        Map<String, Object> raw = webhookPayload(orderCode);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) raw.get("data");
        data.remove("counterAccountBankId");
        data.remove("counterAccountNumber");
        webhookService.handlePaymentRequestWebhook(raw);

        assertThat(lateRefundRows(jdbc, orderCode)).as("khong du du lieu thi khong duoc ghi dong hoan tien")
                .isZero();
        assertThat(unmatchedRow(jdbc, orderCode)).as("khoan tien nay phai nam trong hang doi doi soat")
                .containsEntry("reason", "NO_PAYER_ACCOUNT")
                .containsEntry("status", "PENDING_REVIEW")
                .containsEntry("amount", AMOUNT);
    }

    /**
     * Phep thu then chot cua thiet ke REQUIRES_NEW: khi transaction webhook ROLL BACK, dong ghi nhan
     * trong hang doi doi soat phai SONG SOT. Buoc cho roll back bang cach gui so tien lech tren mot
     * hold con PENDING (WEBHOOK_AMOUNT_MISMATCH - co y khong tu lam tron). Bang chung cua viec roll
     * back da that su xay ra: hang dedupe trong {@code payment_webhook_events} khong con, va hold
     * van con PENDING.
     */
    @Test
    void should_keepUnmatchedPaymentRow_when_webhookTransactionRollsBack() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long orderCode = nextOrderCode();
        UUID holdId = newPendingHold(jdbc, orderCode, "DATE_ADD(NOW(3), INTERVAL 10 MINUTE)");

        Map<String, Object> raw = webhookPayload(orderCode);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) raw.get("data");
        data.put("amount", AMOUNT - 1_000L);

        assertThatThrownBy(() -> webhookService.handlePaymentRequestWebhook(raw))
                .as("lech so tien tren hold con PENDING phai nem loi, khong duoc tu lam tron")
                .isInstanceOf(BusinessException.class);

        assertThat(statusOf(jdbc, holdId)).as("transaction webhook da roll back nen hold khong doi")
                .isEqualTo("PENDING");
        Long dedupeRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE order_code = ?", Long.class,
                String.valueOf(orderCode));
        assertThat(dedupeRows).as("hang dedupe cung bi roll back - day la bang chung roll back da xay ra")
                .isZero();
        assertThat(unmatchedRow(jdbc, orderCode))
                .as("dong ghi nhan PHAI song sot qua roll back (transaction rieng, REQUIRES_NEW)")
                .containsEntry("reason", "APPLY_FAILED")
                .containsEntry("status", "PENDING_REVIEW")
                .containsEntry("amount", AMOUNT - 1_000L);
    }

    /**
     * Dung mot dong trong hang doi doi soat cua ma don hang nay - phep thu that bai neu khong co dung
     * 1. {@code amount} duoc doi ve Long: cot la BIGINT UNSIGNED nen driver tra ve BigInteger, so
     * sanh truc tiep voi hang so long se sai kieu.
     */
    private Map<String, Object> unmatchedRow(JdbcTemplate jdbc, long orderCode) {
        List<Map<String, Object>> found = jdbc.queryForList(
                "SELECT reason, status, amount FROM payment_unmatched_payments WHERE payos_order_code = ?",
                String.valueOf(orderCode));
        assertThat(found).as("phai co dung mot dong doi soat cho ma don hang %d", orderCode).hasSize(1);
        Map<String, Object> row = new HashMap<>(found.get(0));
        row.put("amount", ((Number) row.get("amount")).longValue());
        return row;
    }

    private String statusOf(JdbcTemplate jdbc, UUID holdId) {
        return jdbc.queryForObject("SELECT status FROM payment_escrow_holds WHERE id = UNHEX(REPLACE(?, '-', ''))",
                String.class, holdId.toString());
    }

    private Long lateRefundRows(JdbcTemplate jdbc, long orderCode) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM payment_late_payment_refunds WHERE payos_order_code = ?",
                Long.class, String.valueOf(orderCode));
    }

    /** Du lieu nen day du (Poster, Tasker, Task, ung tuyen, lan dat lich) cho dung 1 ban ghi tam giu. */
    private UUID newPendingHold(JdbcTemplate jdbc, long orderCode, String expiresAtSqlExpression) {
        UUID categoryId = uuidFromHex(jdbc.queryForObject(
                "SELECT HEX(id) FROM user_service_categories LIMIT 1", String.class));
        UUID posterId = insertAccount(jdbc);
        UUID taskerId = insertAccount(jdbc);
        UUID taskId = insertTask(jdbc, posterId, categoryId);
        UUID applicationId = insertApplication(jdbc, taskId, taskerId);
        UUID bookingId = insertBooking(jdbc, applicationId, taskId, posterId, taskerId);
        return insertPendingHold(jdbc, bookingId, posterId, taskerId, orderCode, expiresAtSqlExpression);
    }

    /**
     * MariaDB khong co BIN_TO_UUID() (ham cua MySQL) - doc HEX(id) roi tu chen dau gach ngang.
     */
    private UUID uuidFromHex(String hex) {
        String lower = hex.toLowerCase();
        return UUID.fromString(lower.substring(0, 8) + "-" + lower.substring(8, 12) + "-"
                + lower.substring(12, 16) + "-" + lower.substring(16, 20) + "-" + lower.substring(20));
    }

    /** Ma don hang so nguyen duy nhat - job phai parse duoc bang Long.parseLong() de doi soat. */
    private long nextOrderCode() {
        return Math.abs(System.nanoTime() % 1_000_000_000_000L) * 10 + (long) (Math.random() * 10);
    }

    /**
     * Ban ghi tam giu dang cho tien, moc het han do ben goi quyet dinh (bieu thuc SQL) - lui ve qua
     * khu cho cac phep thu can vong quet an ngay, day ve tuong lai khi can webhook di truoc. Dat
     * moc tuong doi so voi NOW(3) de phep do khong phu thuoc dong ho cua may chay test.
     */
    private UUID insertPendingHold(JdbcTemplate jdbc, UUID bookingId, UUID posterId, UUID taskerId,
            long orderCode, String expiresAtSqlExpression) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO payment_escrow_holds "
                        + "(id, booking_id, poster_id, tasker_id, held_amount, status, payos_order_code, expires_at, "
                        + "version, created_at, updated_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), "
                        + "UNHEX(REPLACE(?, '-', '')), ?, 'PENDING', ?, " + expiresAtSqlExpression
                        + ", 0, NOW(3), NOW(3))",
                id.toString(), bookingId.toString(), posterId.toString(), taskerId.toString(), AMOUNT,
                String.valueOf(orderCode));
        return id;
    }

    private UUID insertBooking(JdbcTemplate jdbc, UUID applicationId, UUID taskId, UUID posterId, UUID taskerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO booking_bookings "
                        + "(id, application_id, task_id, poster_id, tasker_id, fee_base_amount, platform_fee_rate, "
                        + "booking_cancellation_window_hours, status, created_at, updated_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), "
                        + "UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), ?, 0.0800, 2, "
                        + "'PENDING_ESCROW', NOW(3), NOW(3))",
                id.toString(), applicationId.toString(), taskId.toString(), posterId.toString(), taskerId.toString(),
                AMOUNT);
        return id;
    }

    private UUID insertAccount(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_accounts (id, email, password_hash, status, created_at, updated_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), ?, 'x', 'ACTIVE', NOW(3), NOW(3))",
                id.toString(), "race-" + id + "@test.local");
        return id;
    }

    private UUID insertTask(JdbcTemplate jdbc, UUID posterId, UUID categoryId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO task_tasks "
                        + "(id, poster_id, category_id, title, description, address_text, lat, lng, status, created_at, updated_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), 'Race test task', 'desc', 'addr', "
                        + "10.7, 106.7, 'OPEN', NOW(3), NOW(3))",
                id.toString(), posterId.toString(), categoryId.toString());
        return id;
    }

    private UUID insertApplication(JdbcTemplate jdbc, UUID taskId, UUID taskerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO task_applications "
                        + "(id, task_id, tasker_id, proposed_arrival_text, status, created_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), 'Hom nay', 'PENDING', NOW(3))",
                id.toString(), taskId.toString(), taskerId.toString());
        return id;
    }
}
