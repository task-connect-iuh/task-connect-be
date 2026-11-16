package vn.taskconnect.task.repository;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.task.entity.TaskPosterViewState;

/** Truy xuat du lieu bang task_poster_view_states. */
public interface TaskPosterViewStateRepository extends JpaRepository<TaskPosterViewState, UUID> {

    /** Moc da xem cua 1 Poster cho 1 task - UNIQUE (task_id, account_id), toi da 1 ket qua. */
    Optional<TaskPosterViewState> findByTaskIdAndAccountId(UUID taskId, UUID accountId);

    /**
     * Ban nhieu-task cua findByTaskIdAndAccountId - dung tinh posterHasViewed hang loat cho
     * GET /tasks/mine, tranh N+1 query. Gia dinh "chi 1 dong/task" nhu findByTaskIdAndAccountId
     * (chi Poster cua task tung mark-as-viewed task do).
     */
    List<TaskPosterViewState> findByTaskIdIn(Collection<UUID> taskIds);

    /**
     * Upsert nguyen tu moc da xem trong 1 cau lenh - 2 request dong thoi (React StrictMode remount
     * effect) khong con insert trung roi vi pham UNIQUE (task_id, account_id). Cach cu
     * (findBy... roi saveAndFlush + catch DataIntegrityViolationException) KHONG du: saveAndFlush
     * chay trong transaction con cua repository, khi no nem loi thi transaction chung da bi danh dau
     * rollback-only nen catch xong van loi UnexpectedRollbackException luc commit (HTTP 500).
     * Tham so la byte[16] (big-endian, dung dang Hibernate luu UUID vao BINARY(16)) de khong phu thuoc
     * cach driver bind java.util.UUID trong native query.
     */
    @Transactional
    @Modifying
    @Query(value = "INSERT INTO task_poster_view_states (id, task_id, account_id, viewed_at) "
            + "VALUES (:id, :taskId, :accountId, :viewedAt) "
            + "ON DUPLICATE KEY UPDATE viewed_at = VALUES(viewed_at)", nativeQuery = true)
    void upsertViewedAt(@Param("id") byte[] id, @Param("taskId") byte[] taskId, @Param("accountId") byte[] accountId,
            @Param("viewedAt") Instant viewedAt);

    /** Tien ich cho upsertViewedAt() nhan UUID thay vi byte[] - goi tu TaskService. */
    default void upsertViewedAt(UUID id, UUID taskId, UUID accountId, Instant viewedAt) {
        upsertViewedAt(toBytes(id), toBytes(taskId), toBytes(accountId), viewedAt);
    }

    /** UUID -> 16 byte big-endian (msb roi lsb), trung dang Hibernate ghi cot BINARY(16). */
    private static byte[] toBytes(UUID uuid) {
        return ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits()).putLong(uuid.getLeastSignificantBits())
                .array();
    }
}
