package vn.taskconnect.task.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.CancellationReason;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.task.api.SuppliesStatus;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.user.api.LocationType;

/**
 * Mot don ung tuyen nhin tu phia Tasker (man "Viec da nhan"), dung cho
 * GET /api/v1/tasks/applications/mine. Gom ca thong tin toi thieu cua cong viec de FE khong
 * phai goi them request rieng cho tung dong. taskDescription/taskLocationType/
 * taskArrivalNotes/taskSuppliesStatus/taskSuppliesNote them vao (2026-09-14) de FE dung cho
 * nut "Xem chi tiet" o TaskerJobsPage.tsx, cung du lieu voi TaskResponse/TaskFeedItemResponse
 * ben Poster/feed. initiatedBy/expiresAt them tu Round B5 de FE dung cho tab "Loi moi"
 * (INVITED, initiatedBy=POSTER) kem dem nguoc het han.
 * phai goi them request rieng cho tung dong. taskLat/taskLng dung cho tinh nang "Chi duong"
 * (VietMap routing) o FE - xem DirectionsModal.tsx. agreedPriceAmount them (2026-09-28) de FE
 * hien "Ban nhan duoc" (sau khi tru phi nen tang) dung gia THAT da chot qua chat neu co, thay vi
 * chi uoc tinh tu taskBudgetAmount - cung cach tinh voi TaskApplicationResponse.agreedPriceAmount
 * ben phia Poster (xem TaskApplicationService.priceSnapshotFor). hasBooking them cung ngay
 * (2026-09-28) - don UNG VIEN THANG cua UC11 "Chon nguoi nay" GIU NGUYEN status=PENDING (khong
 * chuyen ACCEPTED, xem Javadoc TaskApplicationService.confirm()), nen FE khong the dua vao status
 * de biet da duoc chon hay chua; hasBooking (tu BookingFacade.findByApplicationId) moi la tin
 * hieu dung, dung de FE chuyen the cong viec sang tab "Da nhan" thay vi "Cho xac nhan".
 * bookingStatus them (2026-10-05, vong doi hoan tat) - null khi hasBooking=false, nguoc lai la
 * trang thai THAT cua booking (CONFIRMED/AWAITING_CONFIRMATION/COMPLETED) de FE biet dang o buoc
 * nao ma khong can tu quan ly state cuc bo (xem PostAssignmentFlow.tsx).
 * previousScheduledAt them (2026-10-12, yeu cau nguoi dung) - CHI co gia tri khi
 * status=TIME_CHANGED_NEEDS_RECONFIRM, lay tu dong TaskEditChange (field=SCHEDULED_AT) moi nhat
 * cua task (xem TaskApplicationService.resolvePreviousScheduledAt(), cung bang du lieu voi
 * TaskService.resolveTimeChangeSummary() ben phia Poster) - de FE hien "Gio cu" vs "Gio moi" khi
 * Tasker can xac nhan lai sau khi Poster doi gio. null o moi trang thai khac.
 * pendingProposalAmount/pendingProposalProposedBy them (2026-10-12, yeu cau nguoi dung) - cung
 * nguon du lieu voi TaskApplicationResponse.pendingProposalAmount/pendingProposalProposedBy ben
 * phia Poster (doc tu task_price_history + ChatFacade.hasPendingProposal, xem
 * TaskApplicationService.priceSnapshotFor()). Khac null khi dang co dung 1 de xuat gia PROPOSED
 * chua Dong y/Tu choi/Thu hoi; pendingProposalProposedBy=POSTER la tin hieu de FE hien banner
 * "Nguoi dang vua de xuat gia X cho ban" o the "Viec cua toi" - Dong y/Tu choi de xuat van CHI
 * lam duoc trong khung chat (PriceProposalCard.tsx), banner nay chi dieu huong sang do.
 * timeChangedAt/pendingProposalAt them (2026-10-13, yeu cau nguoi dung) - thoi diem THAT xay ra
 * cua lan doi gio/de xuat gia gan nhat (TaskEditEvent.createdAt / TaskPriceHistory.createdAt),
 * cung dieu kien null voi previousScheduledAt/pendingProposalAmount tuong ung. FE dung 2 moc
 * thoi gian nay de gop banner "doi thoi gian" va "de xuat gia" thanh 1 the duy nhat, sap xep thu
 * tu hien thi theo thoi gian xay ra truoc-sau thay vi thu tu co dinh (yeu cau nguoi dung, man
 * ApplicationRow o TaskerJobsPage.tsx).
 * taskCancelReason them (2026-10-13, yeu cau nguoi dung) - doc lai Task.cancelReason (da co
 * san tu truoc, TaskResponse ben Poster da dung) de FE dung cho the "Ung tuyen da dong" cua
 * Tasker khi Poster huy viec.
 * distanceKm them (2026-10-15, yeu cau nguoi dung) - khoang cach haversine giua toa do ho so
 * Tasker (UserFacade.findOwnLocation) va taskLat/taskLng, dung cho the "Viec cua toi" o
 * TaskerJobsPage.tsx. Null neu Tasker chua khai bao toa do trong ho so (tai khoan cu) - FE an
 * han muc khoang cach trong truong hop nay thay vi hien gia tri sai/gia doan (quyet dinh
 * nguoi dung, lien quan OQ-02 nhung la hien thi thong tin don thuan, khong phai loc/sap xep
 * theo ban kinh nen khong bi chan boi cau hoi do).
 * bookingCompletedAt them (module Khieu nai) - null khi hasBooking=false/booking chua
 * COMPLETED, nguoc lai la moc "Xac nhan hoan tat" that cua booking, cung nguon du lieu voi
 * TaskApplicationResponse.bookingCompletedAt ben phia Poster - dung de man chi tiet khieu nai
 * (KhieuNaiDetailPage.tsx) hien the "DA GIAI NGAN" o ca 2 phia.
 * paymentMethod them (module Khieu nai, 2026-11-09) - cung nguon du lieu voi
 * TaskApplicationResponse.paymentMethod ben phia Poster (BookingSummary.paymentMethod), null khi
 * hasBooking=false. FE dung de tinh dung ty le chia hoan tien 92/8 (FULL_ESCROW) hay Tasker tra
 * lai toan bo (FEE_ONLY_ESCROW) o man khieu nai - truoc khi co field nay FE luon mac dinh coi
 * nhu FULL_ESCROW du booking la FEE_ONLY_ESCROW (nguoi dung bao loi 2026-11-09).
 * pendingRescheduleProposedTime them (2026-10-27, yeu cau nguoi dung) - gio lam viec moi ma POSTER
 * de xuat (RESCHEDULE_PROPOSAL dang PROPOSED, Tasker chua tra loi), doc qua
 * ChatFacade.findPendingRescheduleProposals(). null khi khong co de xuat nao, HOAC de xuat do chinh
 * Tasker tao (luc do la Poster phai tra loi, khong phai viec cua Tasker). Dung de the "Viec cua
 * toi" ghi ro "Nguoi dang de xuat doi gio sang ..." va dua viec vao tab "Can ban xu ly".
 * cancellationReason them (V152, 2026-12-17, quyet dinh nguoi dung) - cung nguon du lieu voi
 * TaskApplicationResponse.cancellationReason ben phia Poster (BookingSummary.cancellationReason), chi
 * khac null khi bookingStatus = CANCELLED. Dung de Tasker biet booking bi huy vi ly do gi
 * (vd TASKER_NO_SHOW/TASKER_CANCELLED_MID_JOB la do chinh Tasker, ghi nhan vi pham).
 */
public record MyApplicationResponse(
        UUID applicationId,
        TaskApplicationStatus status,
        TaskApplicationInitiator initiatedBy,
        Instant expiresAt,
        String proposedArrivalText,
        String message,
        Instant createdAt,
        Instant respondedAt,
        UUID taskId,
        String taskTitle,
        String taskDescription,
        String taskAddressText,
        LocationType taskLocationType,
        String taskArrivalNotes,
        SuppliesStatus taskSuppliesStatus,
        String taskSuppliesNote,
        BigDecimal taskLat,
        BigDecimal taskLng,
        Long taskBudgetAmount,
        Instant taskScheduledAt,
        TaskStatus taskStatus,
        UUID categoryId,
        String categoryName,
        String posterName,
        UUID posterId,
        List<String> taskImageUrls,
        Long agreedPriceAmount,
        boolean hasBooking,
        BookingStatus bookingStatus,
        Instant previousScheduledAt,
        Long pendingProposalAmount,
        TaskApplicationInitiator pendingProposalProposedBy,
        Instant timeChangedAt,
        Instant pendingProposalAt,
        String taskCancelReason,
        Double distanceKm,
        Instant pendingRescheduleProposedTime,
        // Moc NGAY tien (2026-10-28, khoi "Thong ke" o Tong quan) - cung nghia voi
        // TaskResponse.escrowHeldAt/escrowReleasedAt; null khi chua co booking / chua giai ngan.
        Instant escrowHeldAt,
        Instant escrowReleasedAt,
        // Ly do don dang TIME_CHANGED_NEEDS_RECONFIRM (2026-11-06, gop xac nhan gio va gia thanh 1 nut "Van nhan
        // viec"): timeChangePending = Poster da doi gio ma Tasker chua xac nhan; priceRejectionPending = Poster da
        // tu choi de xuat gia ma chua co gia moi duoc hai ben dong y / chua xac nhan. Ca hai false khi don khong
        // o trang thai nay. previousScheduledAt/timeChangedAt chi co gia tri khi timeChangePending.
        boolean timeChangePending,
        boolean priceRejectionPending,
        // Viec gap (2026-11-15, V115) - xem TaskResponse.urgent; de the viec cua Tasker hien nhan "Viec gap".
        boolean taskUrgent,
        Instant bookingCompletedAt,
        PaymentMethod paymentMethod,
        // Them 2026-11-09 (rework "lam lai, khong hoan tien") - cung nguon du lieu voi
        // TaskApplicationResponse ben phia Poster (xem Javadoc do).
        Instant reworkDueAt,
        Instant reworkSubmittedAt,
        Instant reworkReviewDueAt,
        int reworkCount,
        CancellationReason cancellationReason
) {
}
