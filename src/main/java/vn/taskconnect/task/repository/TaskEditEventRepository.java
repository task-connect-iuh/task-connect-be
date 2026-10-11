package vn.taskconnect.task.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.task.entity.TaskEditEvent;

/** Truy xuat du lieu bang task_edit_events (UC07). */
public interface TaskEditEventRepository extends JpaRepository<TaskEditEvent, UUID> {

    /**
     * Cac lan sua co doi SCHEDULED_AT cua 1 task, moi nhat truoc - dung Pageable(0,1) de lay
     * dung 1 dong (JPQL khong co LIMIT truc tiep). Dung cho TaskService tinh TimeChangeSummaryResponse
     * va TaskApplicationService gan refTaskEditEventId cho WITHDRAWN/TIME_RECONFIRMED (yeu cau
     * nguoi dung 2026-10-06, banner thong bao).
     */
    @Query("SELECT e FROM TaskEditEvent e WHERE e.taskId = :taskId AND EXISTS "
            + "(SELECT c FROM TaskEditChange c WHERE c.eventId = e.id AND c.field = vn.taskconnect.task.api.TaskEditableField.SCHEDULED_AT) "
            + "ORDER BY e.createdAt DESC")
    List<TaskEditEvent> findWithScheduledAtChangeOrderByCreatedAtDesc(@Param("taskId") UUID taskId,
            Pageable pageable);
}
