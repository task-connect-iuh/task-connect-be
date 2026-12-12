package vn.taskconnect.task.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.entity.Task;

/**
 * Truy xuat du lieu bang task_tasks. Chi module Task duoc inject truc tiep repository nay -
 * module khac phai goi qua TaskFacade.
 */
public interface TaskRepository extends JpaRepository<Task, UUID> {

    /** Danh sach cong viec cua mot Poster, moi dang gan day nhat truoc - dung cho GET /tasks/mine. */
    List<Task> findByPosterIdOrderByCreatedAtDesc(UUID posterId);

    /**
     * Feed cong viec dang mo cho Tasker duyet (UC10, muc don gian - chua Redis Geo/ban kinh,
     * xem docs/TASK-MODULE-SPLIT.md), khong loc category. Loc theo tu khoa lam o tang service
     * (in-memory) vi pham vi con nho, chua can FULLTEXT.
     */
    List<Task> findByStatusOrderByCreatedAtDesc(TaskStatus status);

    /** Nhu tren, co loc them theo danh muc dich vu. */
    List<Task> findByStatusAndCategoryIdOrderByCreatedAtDesc(TaskStatus status, UUID categoryId);

    /** Doc 1 cong viec dung trang thai - dung cho GET /tasks/{taskId}/browse (Tasker xem chi tiet 1 viec dang mo). */
    Optional<Task> findByIdAndStatus(UUID id, TaskStatus status);

    /** Dem so cong viec theo tung trang thai - dung cho AdminDashboardService (donut "Phan bo trang thai Task"). */
    @Query("select t.status as status, count(t) as cnt from Task t group by t.status")
    List<TaskStatusCount> countByStatusGrouped();

    /** Thoi diem tao cua moi cong viec trong [from, to) - dung cho AdminDashboardService gom nhom "Task moi". */
    @Query("select t.createdAt from Task t where t.createdAt >= :from and t.createdAt < :to")
    List<Instant> findCreatedAtByCreatedAtBetween(@Param("from") Instant from, @Param("to") Instant to);

    /** Viec dung trang thai va co gio hen truoc moc cho truoc - dung boi TaskExpiryService de quet viec OPEN qua gio hen. */
    List<Task> findByStatusAndScheduledAtBefore(TaskStatus status, java.time.Instant before);

    /** So viec cua 1 Poster khong nam trong cac trang thai cho truoc - dung dem "viec da dang len" (bo PENDING_REVIEW/REJECTED). */
    long countByPosterIdAndStatusNotIn(UUID posterId, java.util.Collection<TaskStatus> statuses);

    /** So viec cua 1 Poster o cac trang thai cho truoc - dung lam mau so "ung tuyen trung binh moi viec" (chi viec da het giai doan nhan ung vien). */
    long countByPosterIdAndStatusIn(UUID posterId, java.util.Collection<TaskStatus> statuses);

    /** Projection cho countByStatusGrouped() - interface-based projection cua Spring Data JPA. */
    interface TaskStatusCount {
        TaskStatus getStatus();

        long getCnt();
    }
}
