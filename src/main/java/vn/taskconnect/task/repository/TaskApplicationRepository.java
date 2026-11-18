package vn.taskconnect.task.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.entity.TaskApplication;

/**
 * Truy xuat du lieu bang task_applications. Chi module Task duoc inject truc tiep repository
 * nay - module khac phai goi qua TaskFacade.
 */
public interface TaskApplicationRepository extends JpaRepository<TaskApplication, UUID> {

    /** Toan bo don ung tuyen cua mot cong viec - dung cho Poster xem danh sach ung vien. */
    List<TaskApplication> findByTaskId(UUID taskId);

    /**
     * Nhu findByTaskId nhung loai cac dong "vo chua" (externalInviteRef khac null, tao boi
     * createAcceptedApplicationForExternalInvite) - dung cho listApplicantsForOwner, Poster
     * khong nen thay dong nay lan trong danh sach ung vien thuc su.
     */
    List<TaskApplication> findByTaskIdAndExternalInviteRefIsNull(UUID taskId);

    /**
     * Nhu findByTaskerIdOrderByCreatedAtDesc nhung loai cac dong "vo chua" - dung cho
     * listMyApplications ("Viec da nhan"), Tasker da thay cong viec nay qua man "Loi moi ban
     * nhan duoc" (module Matching) roi, khong nen thay lap mot dong nua o day.
     */
    List<TaskApplication> findByTaskerIdAndExternalInviteRefIsNullOrderByCreatedAtDesc(UUID taskerId);

    /**
     * Toan bo don (moi trang thai, co the nhieu dong theo thoi gian tu Round B5 sua lai - xem
     * V33__drop_unique_task_applications_task_tasker.sql) cho 1 cap task+tasker, dung 1 trong
     * cac trang thai da cho - dung de kiem tra "co dong nao dang chan ung tuyen/moi lai khong"
     * (ACTIVE hoac DECLINED/REJECTED, xem TaskApplicationService.requireNoBlockingApplication).
     */
    List<TaskApplication> findByTaskIdAndTaskerIdAndStatusIn(UUID taskId, UUID taskerId,
            Collection<TaskApplicationStatus> statuses);

    /**
     * Toan bo don cua 1 Tasker dang dung 1 trong cac trang thai da cho - dung de suy ra tap
     * taskId can loai khoi feed tim viec (TaskApplicationService.browseOpenTasks), tai su dung
     * cung dinh nghia BLOCKING_APPLICATION_STATUSES voi requireNoBlockingApplication (da ung
     * tuyen/dang cho hoac tung bi tu choi thi khong con thay lai trong feed).
     */
    List<TaskApplication> findByTaskerIdAndStatusIn(UUID taskerId, Collection<TaskApplicationStatus> statuses);

    /**
     * Ban nhieu-task cua findByTaskIdAndExternalInviteRefIsNull - dung tinh newApplicantCount
     * hang loat cho GET /tasks/mine (2026-10-10, yeu cau nguoi dung: hien dau hieu "co ung vien
     * moi" tren the cong viec o danh sach "Viec cua toi"), tranh N+1 query so voi goi rieng cho
     * tung task. Tra ve MOI trang thai (ke ca da WITHDRAWN/REJECTED) vi "ung vien moi" tinh tu
     * luc ung tuyen, khong phai trang thai hien tai - xem TaskService.countNewApplicants.
     */
    List<TaskApplication> findByTaskIdInAndExternalInviteRefIsNull(Collection<UUID> taskIds);

    /** Lay dung 1 don theo id, kem rang buoc thuoc ve dung task - dung cho confirm/reject. */
    Optional<TaskApplication> findByIdAndTaskId(UUID id, UUID taskId);

    /** Lay dung 1 don theo id, kem rang buoc thuoc ve dung task va dung Tasker - dung cho withdraw. */
    Optional<TaskApplication> findByIdAndTaskIdAndTaskerId(UUID id, UUID taskId, UUID taskerId);

    /**
     * Toan bo applicationId ma accountId la Poster (chu task, qua JOIN noi bo trong cung
     * module Task) hoac Tasker (nguoi gui don) - dung cho TaskFacade.listApplicationIdsForAccount,
     * de Chat liet ke Inbox ma khong phai tu query bang task_tasks (cam JOIN xuyen module).
     */
    @Query("SELECT a.id FROM TaskApplication a JOIN Task t ON t.id = a.taskId "
            + "WHERE a.taskerId = :accountId OR t.posterId = :accountId")
    List<UUID> findApplicationIdsInvolvingAccount(@Param("accountId") UUID accountId);

    /** So don dang dung 1 trang thai cho 1 task - dung de dem so loi moi INVITED dang cho (TSK-409-INVITE_LIMIT_REACHED). */
    long countByTaskIdAndStatus(UUID taskId, TaskApplicationStatus status);

    /**
     * Toan bo don dang dung 1 trang thai cho nhieu task cung luc - dung de tinh pendingApplicantCount
     * hang loat cho GET /tasks/mine (tab "Can xu ly"), tranh N+1 query so voi goi countByTaskIdAndStatus
     * rieng cho tung task.
     */
    List<TaskApplication> findByTaskIdInAndStatus(Collection<UUID> taskIds, TaskApplicationStatus status);

    /**
     * So don dang dung 1 trong nhieu trang thai cho 1 task - dung cho khoa Tang 2 cua UC07
     * (TaskService.ACTIVE_STATUSES_ON_TASK_CANCEL: PENDING/INQUIRING/INVITED/
     * TIME_CHANGED_NEEDS_RECONFIRM), RONG hon countByTaskIdAndStatus(PENDING) don thuan.
     */
    long countByTaskIdAndStatusIn(UUID taskId, Collection<TaskApplicationStatus> statuses);

    /**
     * Ban nhieu-trang-thai cua findByTaskIdInAndStatus - dung tinh budgetLocked hang loat cho
     * GET /tasks/mine, tranh N+1 query so voi goi countByTaskIdAndStatusIn rieng cho tung task.
     */
    List<TaskApplication> findByTaskIdInAndStatusIn(Collection<UUID> taskIds, Collection<TaskApplicationStatus> statuses);

    /** Toan bo don dang dung 1 trang thai va da qua han - dung boi InviteExpirySweeperJob de quet loi moi INVITED qua expires_at. */
    List<TaskApplication> findByStatusAndExpiresAtBefore(TaskApplicationStatus status, Instant instant);

    /**
     * So don Tasker TU UNG TUYEN (initiatedBy = TASKER, khong tinh vo chua cua loi moi ngoai he thong) o cac trang thai
     * cho truoc - dung tinh "ty le nhan viec thanh cong" (2026-11-11): tu so = ACCEPTED, mau so = ACCEPTED + REJECTED +
     * REJECTED_AUTO. Hoi tham (INQUIRING) va loi moi cua Poster khong phai don ung tuyen nen khong nam trong statuses.
     */
    @Query("select count(a) from TaskApplication a where a.taskerId = :taskerId and a.initiatedBy = :initiatedBy "
            + "and a.externalInviteRef is null and a.status in :statuses")
    long countTaskerApplicationsByStatuses(@Param("taskerId") UUID taskerId,
            @Param("initiatedBy") TaskApplicationInitiator initiatedBy,
            @Param("statuses") Collection<TaskApplicationStatus> statuses);

    /**
     * Tong so don ung tuyen (Tasker tu ung tuyen, o cac trang thai cho truoc) ma cac viec cua 1 Poster nhan duoc - dung
     * tinh "ung tuyen trung binh moi viec" (2026-11-11). JOIN noi bo trong cung module Task. Chi tinh don cua cac viec co
     * trang thai trong {@code taskStatuses} (2026-11-18: bo viec con OPEN/da huy khoi so lieu).
     */
    @Query("select count(a) from TaskApplication a join Task t on t.id = a.taskId where t.posterId = :posterId "
            + "and t.status in :taskStatuses "
            + "and a.initiatedBy = :initiatedBy and a.externalInviteRef is null and a.status in :statuses")
    long countApplicationsReceivedByPoster(@Param("posterId") UUID posterId,
            @Param("taskStatuses") Collection<vn.taskconnect.task.api.TaskStatus> taskStatuses,
            @Param("initiatedBy") TaskApplicationInitiator initiatedBy,
            @Param("statuses") Collection<TaskApplicationStatus> statuses);
}
