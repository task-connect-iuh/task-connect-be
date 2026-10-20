package vn.taskconnect.task.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.task.api.SuppliesStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.user.api.LocationType;

/**
 * Phan hoi day du mot cong viec, dung chung cho POST /tasks, GET /tasks/mine, GET /tasks/{id}.
 */
public record TaskResponse(
        UUID id,
        UUID posterId,
        UUID categoryId,
        String categoryName,
        String title,
        String description,
        String addressText,
        BigDecimal lat,
        BigDecimal lng,
        LocationType locationType,
        String arrivalNotes,
        SuppliesStatus suppliesStatus,
        String suppliesNote,
        Long budgetAmount,
        Instant scheduledAt,
        int estimatedWorkersNeeded,
        TaskStatus status,
        // Ly do admin tu choi (task_tasks.rejection_reason) - null tru khi status = REJECTED, dung o
        // FE de Poster xem vi sao cong viec bi tu choi (xem TaskController.rejectFlaggedTask).
        String rejectionReason,
        // Ly do Poster tu huy (task_tasks.cancel_reason) - null tru khi status = CANCELLED, dung o
        // FE de Tasker/applicant xem vi sao cong viec bi huy (xem TaskService.cancelTask).
        String cancelReason,
        List<String> imageUrls,
        Instant createdAt,
        Instant updatedAt,
        // So don ung tuyen dang PENDING (cho Poster xac nhan/tu choi) cua task nay - dung o FE de
        // loc tab "Can xu ly" trong Viec cua toi (chi tinh cho task OPEN, xem TaskService.getMyTasks).
        int pendingApplicantCount,
        // So don dang INQUIRING (hoi them, chua chinh thuc ung tuyen) cua task nay (2026-10-06,
        // yeu cau nguoi dung) - dung o the danh sach "Viec cua toi" de Poster thay con bao nhieu
        // nguoi dang hoi them khi task con OPEN va chua chon Tasker nao (xem TaskRow.tsx).
        int inquiringApplicantCount,
        // Ngan sach (Tang 2, UC07) co dang bi khoa hay khong - true khi con BAT KY don
        // PENDING/INQUIRING/INVITED/TIME_CHANGED_NEEDS_RECONFIRM nao (xem TaskService.
        // ACTIVE_STATUSES_ON_TASK_CANCEL), RONG hon pendingApplicantCount o tren (chi dem PENDING,
        // dung rieng cho tab "Can xu ly"/thong bao huy) - yeu cau nguoi dung 2026-09-30: 1 don dang
        // hoi them hoac duoc moi cung du de khoa, khong can doi den luc thanh don ung tuyen PENDING.
        boolean budgetLocked,
        // Vat tu (suppliesStatus/suppliesNote, Tang 2, UC07) co dang bi khoa hay khong - HEP hon
        // budgetLocked o tren: CHI true khi co don PENDING/TIME_CHANGED_NEEDS_RECONFIRM (xem
        // TaskService.PENDING_LIKE_STATUSES) - INQUIRING/INVITED KHONG khoa vat tu, van sua duoc
        // (yeu cau nguoi dung 2026-09-30, vong 2: vat tu it nhay cam hon ngan sach).
        boolean suppliesLocked,
        // Id application da duoc chon o UC11 cho task nay, null neu task chua ASSIGNED (xem
        // TaskService.resolveBooking) - them 2026-10-02 de FE (TaskDetailDialog) co
        // cach lay applicationId ma goi API tong hop "Chi phi phat sinh"
        // (GET /tasks/applications/{applicationId}/extra-costs/summary), khong phai tu suy doan.
        UUID winningApplicationId,
        // Task ASSIGNED nay co dang "can Poster xu ly" hay khong (2026-10-06, yeu cau nguoi dung) -
        // true khi Booking dang AWAITING_CONFIRMATION (Tasker da bao xong, cho Poster xac nhan hoan
        // tat) HOAC co 1 batch chi phi phat sinh dang PENDING cho winningApplicationId (cho Poster
        // duyet/tu choi) - xem TaskService.resolveNeedsPosterAction. LUON false neu task chua
        // ASSIGNED (dung dieu kien nay o FE de 1 task co the nam dong thoi o CA tab "Da giao" lan
        // "Can ban xu ly" trong Viec cua toi, khac voi nhanh OPEN cua "Can ban xu ly" von da dung
        // rieng pendingApplicantCount o tren).
        boolean needsPosterAction,
        // "Chi phi da chot" (2026-10-06, yeu cau nguoi dung) = feeBaseAmount cua booking (gia chot
        // luc "Chon nguoi nay") + tong cac batch chi phi phat sinh da duyet - xem TaskService.
        // resolveFinalAmount. null neu task chua ASSIGNED (chua co booking), FE fallback ve
        // budgetAmount/"Thoa thuan" trong truong hop do.
        Long finalAmount,
        // Ten hien thi cua Tasker da duoc chon o UC11 cho task nay (2026-10-06, yeu cau nguoi
        // dung) - dung o the danh sach "Viec cua toi" ben Poster de hien "ai da nhan viec nay"
        // thay cho so luong ung vien khi task da ASSIGNED, xem TaskService.resolveTaskerName.
        // null neu task chua ASSIGNED hoac Tasker chua tung tao ho so.
        String taskerName,
        // Tom tat anh huong cua lan Poster doi "Thoi gian mong muon" gan nhat con hieu luc
        // (2026-10-06, yeu cau nguoi dung) - null neu task chua tung bi doi gio, HOAC da doi
        // nhung khong con ai o trang thai TIME_CHANGED_NEEDS_RECONFIRM nua (xem Javadoc
        // TimeChangeSummaryResponse, chi hien khi "da co pending"). Dung o header khoi "Ung vien"
        // trang Chi tiet cong viec.
        TimeChangeSummaryResponse timeChangeSummary,
        // So don ung tuyen co createdAt SAU moc da xem gan nhat cua Poster cho task nay (2026-10-10,
        // yeu cau nguoi dung) - tinh ca don da WITHDRAWN/REJECTED sau do (van la "da tung co ung
        // vien moi" tai thoi diem ung tuyen, khong phai trang thai hien tai). Chua tung xem (chua
        // co dong task_applicant_read_states nao) coi TAT CA don hien co la "moi". Dung o the cong
        // viec trong danh sach "Viec cua toi" (TaskRow.tsx) de Poster thay ngay co ung vien moi ma
        // khong can mo vao chi tiet - xem TaskService.countNewApplicants.
        int newApplicantCount,
        // Poster da TUNG bam vao mo trang chi tiet cong viec nay chua (2026-10-10, yeu cau nguoi
        // dung) - true ngay sau lan dau mo trang chi tiet, khong bao gio tro lai false (khac
        // newApplicantCount, khong "het moi" theo tung dot thong bao). false cho task vua tao (chua
        // tung mo lai sau khi dang). Dung o the cong viec trong "Viec cua toi" (TaskRow.tsx) de in
        // dam + cham dau dong thong bao "can xu ly" khi false, chu thuong khi true - xem
        // TaskService.markTaskViewedByPoster.
        boolean posterHasViewed,
        // So don (duoi task nay) dang co 1 de xuat gia PROPOSED do CHINH TASKER tao, Poster chua
        // Dong y/Tu choi (2026-10-13, yeu cau nguoi dung) - CHI tinh de xuat do Tasker gui (Poster
        // tu de xuat gia cho chinh minh thi khong can "thong bao cho Poster"), doc dong
        // task_price_history moi nhat cua tung application roi xac nhan qua
        // ChatFacade.findProposalStatusesByPriceHistoryIds() (tu rieng bang nay khong phan biet
        // duoc PROPOSED voi tan du Tu choi/Thu hoi, xem Javadoc TaskPriceHistoryRepository.
        // findTopByApplicationIdOrderByCreatedAtDesc). Dung o the cong viec trong "Viec cua toi"
        // (TaskRow.tsx) de gop vao dong thong bao "can xu ly" cung voi pendingApplicantCount - xem
        // TaskService.pendingPriceProposalCountByTaskId.
        int pendingPriceProposalCount
) {

    /** Anh xa tu entity, ten danh muc (da tra tu UserFacade) va danh sach URL anh sang DTO tra ve FE. */
    public static TaskResponse from(Task task, String categoryName, List<String> imageUrls,
            int pendingApplicantCount, int inquiringApplicantCount, boolean budgetLocked, boolean suppliesLocked,
            UUID winningApplicationId, boolean needsPosterAction, Long finalAmount, String taskerName,
            TimeChangeSummaryResponse timeChangeSummary, int newApplicantCount, boolean posterHasViewed,
            int pendingPriceProposalCount) {
        return new TaskResponse(task.getId(), task.getPosterId(), task.getCategoryId(), categoryName,
                task.getTitle(), task.getDescription(), task.getAddressText(), task.getLat(), task.getLng(),
                task.getLocationType(), task.getArrivalNotes(), task.getSuppliesStatus(), task.getSuppliesNote(),
                task.getBudgetAmount(), task.getScheduledAt(), task.getEstimatedWorkersNeeded(), task.getStatus(),
                task.getRejectionReason(), task.getCancelReason(), imageUrls, task.getCreatedAt(), task.getUpdatedAt(),
                pendingApplicantCount, inquiringApplicantCount, budgetLocked, suppliesLocked, winningApplicationId, needsPosterAction,
                finalAmount, taskerName, timeChangeSummary, newApplicantCount, posterHasViewed, pendingPriceProposalCount);
    }
}
