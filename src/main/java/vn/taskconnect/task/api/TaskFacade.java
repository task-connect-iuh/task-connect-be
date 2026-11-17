package vn.taskconnect.task.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import vn.taskconnect.task.api.dto.ExtraCostBatchSummary;
import vn.taskconnect.task.api.dto.PriceProposalCreated;
import vn.taskconnect.task.api.dto.TaskApplicationParties;
import vn.taskconnect.task.api.dto.TaskEditSummary;
import vn.taskconnect.task.api.dto.TaskSummary;

/**
 * Be mat cong khai duy nhat cua module Task. Module khac chi duoc goi qua day, cam import
 * entity trong {@code task.entity} hoac inject repository cua module Task.
 * entity trong {@code task.entity} hoac inject repository cua module Task. Mo rong tu ban
 * toi gian ban dau khi module Matching (goi y Tasker + moi lam viec) can doc/doi trang thai
 * Task ma khong duoc inject TaskRepository truc tiep.
 */
public interface TaskFacade {

    /** Doc thong tin toi thieu mot cong viec theo id, rong neu khong ton tai. */
    Optional<TaskSummary> findTask(UUID taskId);

    /**
     * Poster chap nhan mot Tasker cho cong viec nay (dung boi Matching khi Tasker accept
     * mot loi moi, tuong duong hanh vi TaskApplicationService.confirm() da co cho luong ung
     * tuyen) - chuyen Task tu OPEN sang ASSIGNED. Nem BusinessException(TASK_NOT_FOUND) neu
     * task khong ton tai hoac khong thuoc ve posterId, TASK_ALREADY_ASSIGNED neu task khong
     * con OPEN. Goi lai dung logic da co trong module Task (khong tao nhanh doi trang thai
     * song song), xem TaskFacadeImpl.
     */
    void assignTask(UUID taskId, UUID posterId);

    // Da xoa createAcceptedApplicationForExternalInvite() (2026-11-16): caller duy nhat la
    // TaskerInviteService.accept() cua luong moi trung lap, nay khong con - loi moi gio la mot
    // task_applications that (status INVITED) nen khong can dong "vo chua" nao de ChatFacade bam
    // vao. Cot external_invite_ref VAN GIU (du lieu cu da sinh ra truoc dot nay) va cac truy van
    // loc externalInviteRefIsNull cung giu nguyen - xem Javadoc TaskApplication.externalInviteRef.

    /**
     * Thong tin 2 ben (Poster/Tasker) cua 1 don ung tuyen, dung boi Chat de kiem tra quyen xem
     * kenh va dung cho Inbox. Rong neu applicationId khong ton tai.
     */
    Optional<TaskApplicationParties> getApplicationParties(UUID applicationId);

    /**
     * Toan bo applicationId ma accountId la Poster (chu task) hoac Tasker (nguoi gui don) -
     * dung boi Chat de liet ke Inbox cua 1 tai khoan.
     */
    List<UUID> listApplicationIdsForAccount(UUID accountId);

    /**
     * Tao 1 de xuat gia moi (UC16 muc 3) - CHI duoc goi tu Chat (khong co endpoint rieng o
     * Task). change_type tu dong theo task.status hien tai, 409 neu dang co 1 de xuat khac
     * chua xu ly (kiem tra qua ChatFacade).
     */
    PriceProposalCreated proposePrice(UUID applicationId, UUID proposerAccountId, long amount, String note);

    /**
     * Ghi nhan 1 de xuat gia duoc Dong y - tu nang INQUIRING len PENDING neu can, cap nhat
     * application.proposed_price. Tra ve amount da chot de Chat dung trong SYSTEM message.
     */
    long acceptPriceProposal(UUID applicationId, UUID priceHistoryId, UUID accepterAccountId);

    /**
     * Poster vua tu choi 1 de xuat gia cua Tasker (2026-11-06): don dang PENDING chuyen sang
     * TIME_CHANGED_NEEDS_RECONFIRM, cho Tasker xac nhan "Van nhan viec" hoac hai ben dong y gia moi. Tra ve true
     * neu don vua chuyen trang thai, false neu khong ap dung. Chat chi goi khi don chua co booking.
     */
    boolean markPriceProposalRejected(UUID applicationId, UUID priceHistoryId, UUID rejecterAccountId);

    /** Doc amount cua 1 dong lich su gia theo id - dung khi Chat can hien lai de xuat cu. */
    Optional<Long> findPriceHistoryAmount(UUID priceHistoryId);

    /**
     * Xoa han het han loi moi (chi co tac dung neu applicationId dang INVITED va
     * actingAccountId chinh la Tasker cua don do) - goi VO DIEU KIEN tu Chat moi khi Tasker co
     * hanh dong trong kenh (gui TEXT, tao/chap nhan PRICE_PROPOSAL, dac ta muc 8, Round B5).
     * Khong lam gi trong moi truong hop khac, an toan de goi bat ky luc nao.
     */
    void clearInviteExpiryIfInvited(UUID applicationId, UUID actingAccountId);

    /**
     * Chi tiet 1 lan Poster sua cong viec (UC07) - dung boi Chat khi nguoi dung bam "Xem chi
     * tiet thay doi" tren SYSTEM message. Rong neu id khong ton tai. KHONG tu kiem tra quyen xem
     * o day - Chat da tu xac dinh nguoi goi la 1 trong 2 ben cua channel truoc khi goi (giong
     * convention cua findPriceHistoryAmount).
     */
    Optional<TaskEditSummary> findTaskEdit(UUID taskEditEventId);

    /**
     * Dong bo scheduledAt cua Task theo gio moi vua duoc dong y qua RESCHEDULE_PROPOSAL (UC16
     * muc 9, sau ASSIGNED) - dung boi Booking ngay sau BookingFacade.acceptReschedule() de
     * Task.scheduledAt luon la nguon duy nhat phan anh "gio dang hen" hien tai, khong lech voi
     * Booking.scheduledAt. Khong lien quan UC07 (Poster tu sua truoc ASSIGNED) - khong tao
     * TaskEditEvent, khong kiem tra quyen (Booking da tu dam bao goi dung ngu canh).
     */
    void syncScheduledAt(UUID taskId, Instant scheduledAt);

    /**
     * Chi tiet 1 batch "Chi phi phat sinh" theo id - dung boi Chat de hien tin nhan
     * EXTRA_COST_BATCH ngay trong khung chat (giong co che refPriceHistoryId/
     * findPriceHistoryAmount cho PRICE_PROPOSAL, bo sung 2026-10-03). Rong neu batchId khong ton
     * tai. Khong tu kiem tra quyen xem o day - Chat da tu xac dinh nguoi goi la 1 trong 2 ben cua
     * channel truoc khi goi toi day (giong convention cua findPriceHistoryAmount/findTaskEdit).
     */
    Optional<ExtraCostBatchSummary> findExtraCostBatch(UUID batchId);

    /**
     * Dong bo Task sang COMPLETED (2026-10-05, quyet dinh nguoi dung) - dung boi Booking ngay
     * sau BookingFacadeImpl.confirmCompletion(), cung transaction (xem Javadoc
     * BookingFacade.confirmCompletion()). Khong tu kiem tra quyen o day - Booking da tu xac dinh
     * actingPosterId la dung poster cua booking truoc khi goi toi day, cung convention voi
     * syncScheduledAt(). Nem IllegalStateException neu task khong dang ASSIGNED (khong nen xay
     * ra tu luong hop le - xem Javadoc Task.markCompleted()).
     */
    void completeTask(UUID taskId);

    /**
     * Dong Task sang CLOSED sau khi ca hai ben da danh gia xong (UC15, 2026-10-14, quyet dinh
     * nguoi dung) - COMPLETED -> CLOSED, buoc luu tru cuoi cung cua vong doi. Dung boi
     * BookingFacadeImpl.closeTaskAfterReviews(), cung convention voi completeTask() (Booking la
     * noi goi, khong tu kiem tra quyen o day - Review/Booking da tu xac dinh dieu kien hop le
     * truoc khi goi toi day). Nem IllegalStateException neu task khong dang COMPLETED (khong nen
     * xay ra tu luong hop le - xem Javadoc Task.close()).
     */
    void closeTask(UUID taskId);

    /**
     * Huy han Task sau khi Poster huy 1 booking dang CONFIRMED truoc gio hen (tinh nang 2026-11-11,
     * SUA LAI cung ngay theo yeu cau nguoi dung - ban dau la mo lai ve OPEN de tim Tasker khac,
     * nguoi dung quyet dinh KHONG ghep lai nua) - ASSIGNED -> CANCELLED thang, KHONG quay lai OPEN.
     * Dung boi BookingFacadeImpl.cancelByPoster(), cung transaction, cung convention voi
     * completeTask() (Booking la noi goi, khong tu kiem tra quyen o day). Nem
     * IllegalStateException neu task khong dang ASSIGNED (khong nen xay ra tu luong hop le - xem
     * Javadoc Task.cancelAfterBookingCancelled()).
     */
    void cancelAfterBookingCancelled(UUID taskId);

    /**
     * Anh chup so luong cong viec theo tung trang thai HIEN TAI (khong loc theo thoi gian) - dung
     * boi AdminDashboardService cho donut "Phan bo trang thai Task" (xem
     * design_handoff_admin_dashboard/README.md muc 2/6). Tra du moi gia tri cua {@link TaskStatus},
     * ke ca 0, de legend FE on dinh.
     */
    Map<TaskStatus, Long> countTasksByStatus();

    /**
     * Thoi diem tao cua moi cong viec trong khoang {@code [from, to)} - dung boi
     * AdminDashboardService de gom nhom "Task moi" theo Ngay/Thang/Quy/Nam (admin tu bucket).
     */
    List<Instant> listTaskCreatedTimestamps(Instant from, Instant to);
}
