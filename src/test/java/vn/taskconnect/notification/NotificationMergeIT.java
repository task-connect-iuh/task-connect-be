package vn.taskconnect.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.taskconnect.notification.api.NotificationFacade;
import vn.taskconnect.notification.api.dto.TaskApplicationCreatedNotice;
import vn.taskconnect.support.AbstractIntegrationTest;

/**
 * Gop thong bao (V99) tren MariaDB that: migration them cot group_count chay duoc, 2 cau UPDATE
 * nguyen tu cua NotificationItemRepository hop le, va nhieu luong cung gop vao 1 dong khong lam mat su kien.
 */
class NotificationMergeIT extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private NotificationFacade facade;

    @Test
    void should_mergeApplicationNotices_intoOneRow_andStartNewRowAfterRead() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID posterId = insertAccount(jdbc);
        UUID taskId = insertTask(jdbc, posterId);

        for (String name : List.of("An", "Bình", "Khánh Gia")) {
            facade.notifyTaskApplicationCreated(new TaskApplicationCreatedNotice(posterId, taskId,
                    insertApplication(jdbc, taskId, insertAccount(jdbc)), "Sửa vòi nước", name));
        }

        List<java.util.Map<String, Object>> rows = rows(jdbc, posterId);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("group_count")).isEqualTo(3);
        assertThat(rows.get(0).get("title")).isEqualTo("Khánh Gia và 2 người khác vừa ứng tuyển \"Sửa vòi nước\"");
        assertThat(rows.get(0).get("application_id")).as("sau khi gop khong tro toi 1 don cu the").isNull();

        jdbc.update("UPDATE notification_items SET read_at = NOW(3) WHERE recipient_account_id = UNHEX(REPLACE(?, '-', ''))",
                posterId.toString());
        facade.notifyTaskApplicationCreated(new TaskApplicationCreatedNotice(posterId, taskId,
                insertApplication(jdbc, taskId, insertAccount(jdbc)), "Sửa vòi nước", "Dũng"));

        assertThat(rows(jdbc, posterId)).as("dong da doc khong bi gop, tao dong moi").hasSize(2);
    }

    @Test
    void should_notLoseEvents_when_manyThreadsMergeConcurrently() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID posterId = insertAccount(jdbc);
        UUID taskId = insertTask(jdbc, posterId);
        int threads = 6;
        List<UUID> applications = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            applications.add(insertApplication(jdbc, taskId, insertAccount(jdbc)));
        }

        CountDownLatch startLine = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                UUID applicationId = applications.get(i);
                String name = "Ung vien " + i;
                futures.add(pool.submit(() -> {
                    startLine.await(5, TimeUnit.SECONDS);
                    facade.notifyTaskApplicationCreated(
                            new TaskApplicationCreatedNotice(posterId, taskId, applicationId, "Sửa vòi nước", name));
                    return null;
                }));
            }
            startLine.countDown();
            for (Future<?> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        // Tranh chap co the tach thanh >1 dong (2 luong cung thay "chua co dong") nhung tong so su kien phai du.
        Long total = jdbc.queryForObject("SELECT COALESCE(SUM(group_count), 0) FROM notification_items "
                + "WHERE recipient_account_id = UNHEX(REPLACE(?, '-', ''))", Long.class, posterId.toString());
        assertThat(total).isEqualTo(threads);
    }

    private List<java.util.Map<String, Object>> rows(JdbcTemplate jdbc, UUID recipientId) {
        return jdbc.queryForList("SELECT title, group_count, application_id "
                + "FROM notification_items WHERE recipient_account_id = UNHEX(REPLACE(?, '-', '')) ORDER BY created_at",
                recipientId.toString());
    }

    private UUID insertAccount(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_accounts (id, email, password_hash, status, created_at, updated_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), ?, 'x', 'ACTIVE', NOW(3), NOW(3))",
                id.toString(), "merge-" + id + "@test.local");
        return id;
    }

    private UUID insertTask(JdbcTemplate jdbc, UUID posterId) {
        String categoryHex = jdbc.queryForObject("SELECT HEX(id) FROM user_service_categories LIMIT 1", String.class);
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO task_tasks "
                        + "(id, poster_id, category_id, title, description, address_text, lat, lng, status, created_at, updated_at) "
                        + "VALUES (UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), UNHEX(?), 'Merge test task', 'desc', 'addr', 10.7, 106.7, 'OPEN', NOW(3), NOW(3))",
                id.toString(), posterId.toString(), categoryHex);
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
