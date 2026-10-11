package vn.taskconnect.task.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.task.entity.TaskApplicantReadState;

/** Truy xuat du lieu bang task_applicant_read_states. */
public interface TaskApplicantReadStateRepository extends JpaRepository<TaskApplicantReadState, UUID> {

    /** Moc da xem cua 1 Poster cho 1 task - UNIQUE (task_id, account_id), toi da 1 ket qua. */
    Optional<TaskApplicantReadState> findByTaskIdAndAccountId(UUID taskId, UUID accountId);

    /**
     * Ban nhieu-task cua findByTaskId - dung tinh newApplicantCount hang loat cho GET /tasks/mine
     * (2026-10-10), tranh N+1 query. Cung gia dinh "chi 1 dong/task" nhu findByTaskId (xem
     * Javadoc do - chi Poster cua task tung mark-as-read).
     */
    List<TaskApplicantReadState> findByTaskIdIn(Collection<UUID> taskIds);

    /**
     * Nhu findByTaskIdAndAccountId nhung khong can accountId - trong thuc te chi Poster cua task
     * (dung 1 nguoi) tung mark-as-read nen chi co toi da 1 dong/task. Dung o
     * TaskApplicationService.toApplicationResponse() de tinh isNewSinceLastView ma khong can nap
     * them Task de lay posterId.
     */
    Optional<TaskApplicantReadState> findByTaskId(UUID taskId);
}
