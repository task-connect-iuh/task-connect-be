package vn.taskconnect.task.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.task.entity.TaskApplicationEvent;

/** Truy xuat du lieu bang task_application_events. */
public interface TaskApplicationEventRepository extends JpaRepository<TaskApplicationEvent, UUID> {

    /** Toan bo lich su cua 1 don ung tuyen, theo thu tu thoi gian - dung de suy ra banner hien tai (xem TaskApplicationService.toApplicationResponse). */
    List<TaskApplicationEvent> findByApplicationIdOrderByCreatedAtAsc(UUID applicationId);

    /**
     * Toan bo event lien quan toi 1 lan Poster doi gio (refTaskEditEventId) - dung de dem
     * reconfirmedCount/withdrawnCount cua TimeChangeSummaryResponse (TaskService).
     */
    List<TaskApplicationEvent> findByRefTaskEditEventId(UUID refTaskEditEventId);
}
