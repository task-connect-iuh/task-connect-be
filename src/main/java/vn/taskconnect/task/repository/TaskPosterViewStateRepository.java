package vn.taskconnect.task.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
