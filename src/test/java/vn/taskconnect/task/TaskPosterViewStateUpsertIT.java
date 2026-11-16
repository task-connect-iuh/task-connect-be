package vn.taskconnect.task;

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
import vn.taskconnect.support.AbstractIntegrationTest;
import vn.taskconnect.task.service.TaskService;

/**
 * markTaskViewedByPoster() goi dong thoi (React StrictMode) khong duoc tra loi UnexpectedRollbackException
 * va chi ghi dung 1 dong - xem TaskPosterViewStateRepository.upsertViewedAt (sua 2026-11-04).
 */
class TaskPosterViewStateUpsertIT extends AbstractIntegrationTest {
    @Autowired DataSource dataSource;
    @Autowired TaskService taskService;
    @Autowired vn.taskconnect.task.repository.TaskPosterViewStateRepository repo;

    @Test
    void should_notFail_whenManyConcurrentMarkViewed_andKeepSingleRow() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID posterId = UUID.randomUUID();
        jdbc.update("INSERT INTO auth_accounts (id, email, password_hash, status, created_at, updated_at) VALUES (UNHEX(REPLACE(?, '-', '')), ?, 'x', 'ACTIVE', NOW(3), NOW(3))", posterId.toString(), "v-" + posterId + "@t.local");
        String categoryHex = jdbc.queryForObject("SELECT HEX(id) FROM user_service_categories LIMIT 1", String.class);
        UUID taskId = UUID.randomUUID();
        jdbc.update("INSERT INTO task_tasks (id, poster_id, category_id, title, description, address_text, lat, lng, status, created_at, updated_at) VALUES (UNHEX(REPLACE(?, '-', '')), UNHEX(REPLACE(?, '-', '')), UNHEX(?), 't', 'd', 'a', 10.7, 106.7, 'OPEN', NOW(3), NOW(3))", taskId.toString(), posterId.toString(), categoryHex);

        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                fs.add(pool.submit(() -> { start.await(5, TimeUnit.SECONDS); taskService.markTaskViewedByPoster(posterId, taskId); return null; }));
            }
            start.countDown();
            for (Future<?> f : fs) f.get(20, TimeUnit.SECONDS); // nem loi neu co request 500
        } finally { pool.shutdownNow(); }
        taskService.markTaskViewedByPoster(posterId, taskId); // lan sau (da co dong) cung phai chay

        Long rows = jdbc.queryForObject("SELECT COUNT(*) FROM task_poster_view_states WHERE task_id = UNHEX(REPLACE(?, '-', '')) AND account_id = UNHEX(REPLACE(?, '-', ''))", Long.class, taskId.toString(), posterId.toString());
        assertThat(rows).isEqualTo(1L);
        // id duoc luu dung 16 byte va doc lai duoc qua JPA (khong sai thu tu byte).
        Long viaJpa = jdbc.queryForObject("SELECT COUNT(*) FROM task_poster_view_states WHERE LENGTH(id) = 16 AND LENGTH(task_id) = 16", Long.class);
        assertThat(viaJpa).isGreaterThan(0L);
        assertThat(repo.findByTaskIdAndAccountId(taskId, posterId)).as("doc lai qua JPA").isPresent();
    }
}
