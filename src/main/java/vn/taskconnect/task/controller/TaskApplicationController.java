package vn.taskconnect.task.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;
import vn.taskconnect.task.dto.request.ApplyToTaskRequest;
import vn.taskconnect.task.dto.request.ConfirmApplicationRequest;
import vn.taskconnect.task.dto.request.ConfirmExtraCostPriceRequest;
import vn.taskconnect.task.dto.request.ExtraCostImageUploadUrlRequest;
import vn.taskconnect.task.dto.request.InquireRequest;
import vn.taskconnect.task.dto.request.InviteTaskerRequest;
import vn.taskconnect.task.dto.request.RejectReworkRequest;
import vn.taskconnect.task.dto.request.SubmitExtraCostBatchRequest;
import vn.taskconnect.task.dto.request.SubmitReworkRequest;
import vn.taskconnect.task.dto.request.UpdateBookingLocationRequest;
import vn.taskconnect.task.dto.request.WithdrawExtraCostBatchRequest;
import vn.taskconnect.task.dto.response.BookingRedirectResponse;
import vn.taskconnect.task.dto.response.ConfirmApplicationResponse;
import vn.taskconnect.task.dto.response.EarningLedgerEntryResponse;
import vn.taskconnect.task.dto.response.ExtraCostImageUploadUrlResponse;
import vn.taskconnect.task.dto.response.ExtraCostMoneySummaryResponse;
import vn.taskconnect.task.dto.response.MyApplicationResponse;
import vn.taskconnect.task.dto.response.BookingPayoutStatusResponse;
import vn.taskconnect.task.dto.response.MyPlatformFeeObligationResponse;
import vn.taskconnect.task.dto.response.ScheduleConflictResponse;
import vn.taskconnect.task.dto.response.TaskApplicationResponse;
import vn.taskconnect.task.dto.response.TaskFeedItemResponse;
import vn.taskconnect.task.dto.response.TaskPriceHistoryEntryResponse;
import vn.taskconnect.task.dto.response.ApplicationActivityStatsResponse;
import vn.taskconnect.task.service.TaskActivityStatsService;
import vn.taskconnect.task.service.TaskApplicationService;
import vn.taskconnect.task.service.TaskExtraCostImageUploadService;
import vn.taskconnect.task.service.TaskExtraCostService;

/**
 * Endpoint tim/ung tuyen cong viec (UC10, phia Tasker) va Poster xac nhan ung vien (UC11, gioi
 * han doi trang thai Task/Application - chua tao Booking that, xem
 * docs/TASK-MODULE-SPLIT.md). File rieng voi TaskController.java (phia Poster dang/xem viec
 * cua minh) de tranh dung cham, cung mot module vn.taskconnect.task. Tu 2026-10-02 them cac
 * endpoint "Chi phi phat sinh" (xem TaskExtraCostService) - chung mot controller vi cung xoay
 * quanh 1 applicationId da duoc chon o UC11, giong price-history.
 */
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskApplicationController {

    private static final Logger log = LoggerFactory.getLogger(TaskApplicationController.class);

    private final TaskApplicationService applicationService;
    private final TaskExtraCostService extraCostService;
    private final TaskExtraCostImageUploadService extraCostImageUploadService;
    private final BookingFacade bookingFacade;
    private final TaskActivityStatsService activityStatsService;

    public TaskApplicationController(TaskApplicationService applicationService,
            TaskExtraCostService extraCostService, TaskExtraCostImageUploadService extraCostImageUploadService,
            BookingFacade bookingFacade, TaskActivityStatsService activityStatsService) {
        this.applicationService = applicationService;
        this.extraCostService = extraCostService;
        this.extraCostImageUploadService = extraCostImageUploadService;
        this.bookingFacade = bookingFacade;
        this.activityStatsService = activityStatsService;
    }

    /** Feed cong viec dang mo cho Tasker duyet, loc tuy chon theo danh muc va tu khoa. Khong hien viec do chinh tai khoan nay dang (vai tro Poster). */
    @GetMapping
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<TaskFeedItemResponse>> browseOpenTasks(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestParam(required = false) UUID categoryId, @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(applicationService.browseOpenTasks(principal.accountId(), categoryId, keyword));
    }

    /** Xem chi tiet 1 cong viec dang mo - dung khi Tasker vao thang URL chi tiet, khong qua danh sach feed. */
    @GetMapping("/{taskId}/browse")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskFeedItemResponse> getOpenTaskForBrowse(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId) {
        return ApiResponse.ok(applicationService.getOpenTaskForBrowse(principal.accountId(), taskId));
    }

    /**
     * Cac viec Tasker da nhan co gio hen trung voi viec nay - FE goi truoc khi ung tuyen de hien
     * dialog canh bao mem (rong = khong trung). Chi tham khao, khong chan ung tuyen.
     */
    @GetMapping("/{taskId}/schedule-conflicts")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<ScheduleConflictResponse>> getScheduleConflicts(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId) {
        return ApiResponse.ok(applicationService.listScheduleConflicts(principal.accountId(), taskId));
    }

    /** Tasker gui don ung tuyen mot cong viec. */
    @PostMapping("/{taskId}/applications")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> apply(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @Valid @RequestBody ApplyToTaskRequest request) {
        return ApiResponse.ok(applicationService.apply(principal.accountId(), taskId, request), "Đã gửi ứng tuyển.");
    }

    /** Tasker bam "Nhan tin hoi them" - tu dong tao don INQUIRING + mo kenh chat ngay (UC16 muc 2). */
    @PostMapping("/{taskId}/applications/inquire")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> inquire(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @Valid @RequestBody InquireRequest request) {
        return ApiResponse.ok(applicationService.createInquiry(principal.accountId(), taskId, request),
                "Đã gửi lời hỏi thêm.");
    }

    /** Tasker rut mot don dang PENDING hoac INQUIRING cua chinh minh. */
    @PostMapping("/{taskId}/applications/{applicationId}/withdraw")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> withdraw(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.withdraw(principal.accountId(), taskId, applicationId),
                "Đã rút ứng tuyển.");
    }

    /**
     * Tasker bam "Van nhan viec" sau khi Poster doi "Thoi gian mong muon" cua cong viec (UC07
     * Tier 3) - don dang TIME_CHANGED_NEEDS_RECONFIRM tro ve PENDING.
     */
    @PostMapping("/{taskId}/applications/{applicationId}/reconfirm")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> reconfirmAfterTimeChange(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.reconfirmAfterTimeChange(principal.accountId(), taskId, applicationId),
                "Đã xác nhận vẫn nhận công việc này.");
    }

    /**
     * Tasker bam "Ung tuyen" tu the "Dang hoi them" - chuyen thang 1 don dang INQUIRING thanh
     * PENDING, khong bat buoc phai thuong luong gia truoc trong chat (xem Javadoc
     * TaskApplicationService.applyFromInquiry()).
     */
    @PostMapping("/{taskId}/applications/{applicationId}/apply-from-inquiry")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> applyFromInquiry(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.applyFromInquiry(principal.accountId(), taskId, applicationId),
                "Đã gửi ứng tuyển.");
    }

    /** Toan bo don ung tuyen cua chinh Tasker dang goi (moi trang thai) - dung cho man "Viec da nhan". */
    @GetMapping("/applications/mine")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<MyApplicationResponse>> getMyApplications(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(applicationService.listMyApplications(principal.accountId()));
    }

    /**
     * Chi so hoat dong ung tuyen cua chinh tai khoan dang goi (man "Hieu qua ho so", 2026-11-11): ty le nhan viec thanh
     * cong (vai Tasker) va ung tuyen trung binh moi viec (vai Poster). Tai khoan nao cung co - khong gate theo role.
     */
    @GetMapping("/applications/my-activity-stats")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ApplicationActivityStatsResponse> getMyActivityStats(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(activityStatsService.getStats(principal.accountId()));
    }

    /** So thu nhap (danh sach yeu cau chi tra kem ten viec) cua chinh Tasker dang goi - man "Thu nhap của tôi". */
    @GetMapping("/applications/my-earnings")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<EarningLedgerEntryResponse>> getMyEarnings(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(applicationService.listMyEarnings(principal.accountId()));
    }

    /**
     * Danh sach nghia vu nop phi nen tang CHUA tra cua chinh Tasker dang goi (luong "tra tien
     * mat", quyet dinh nguoi dung 2026-10-15) - dung cho banner nhac no o TaskerOverview/
     * TaskerJobsPage, de Tasker thay ngay ca khi khong mo dung trang chi tiet cong viec lien quan.
     */
    @GetMapping("/applications/my-platform-fee-obligations")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<List<MyPlatformFeeObligationResponse>> getMyPlatformFeeObligations(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ApiResponse.ok(applicationService.listMyPlatformFeeObligations(principal.accountId()));
    }

    /**
     * Toan bo lich su gia (chi ghi them) cua 1 application - dung cho man "Lich su gia". Ca
     * Poster va Tasker cua don do xem duoc (khong @PreAuthorize theo role, kiem tra quyen o
     * chinh service qua chinh application/task, giong nguyen tac cua ChatController).
     */
    @GetMapping("/applications/{applicationId}/price-history")
    public ApiResponse<List<TaskPriceHistoryEntryResponse>> getPriceHistory(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.listPriceHistory(principal.accountId(), applicationId));
    }

    /** Poster xem danh sach ung vien cua mot cong viec cua chinh minh. */
    @GetMapping("/{taskId}/applications")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<List<TaskApplicationResponse>> getApplicants(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId) {
        return ApiResponse.ok(applicationService.listApplicantsForOwner(principal.accountId(), taskId));
    }

    /**
     * Poster vua roi trang "Chi tiet cong viec" (2026-10-06, yeu cau nguoi dung) - doi moc da xem
     * danh sach ung vien sang bay gio, lam cac banner thong bao "moi" (ung vien moi/da rut) het
     * hien o lan xem tiep theo. Goi fire-and-forget tu FE khi unmount, xem Javadoc
     * TaskApplicationService.markApplicantsViewed().
     */
    @PostMapping("/{taskId}/applications/mark-viewed")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<Void> markApplicantsViewed(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId) {
        applicationService.markApplicantsViewed(principal.accountId(), taskId);
        return ApiResponse.ok(null);
    }

    /**
     * Kiem tra nhanh truoc khi mo dialog chon phuong thuc thanh toan: tra 200 neu ung vien chon duoc, 409
     * TASKER_SCHEDULE_CONFLICT neu Tasker da nhan viec khac trung gio (cung dieu kien chan voi confirm()).
     */
    @GetMapping("/{taskId}/applications/{applicationId}/selectable")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<Void> checkCandidateSelectable(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @PathVariable UUID applicationId) {
        applicationService.assertCandidateSelectable(principal.accountId(), taskId, applicationId);
        return ApiResponse.ok(null);
    }

    /**
     * UC11 "Chon nguoi nay" - tao booking-lite o PENDING_ESCROW roi goi tiep
     * BookingFacade.requestEscrowCheckoutLink() de lay link PayOS, gan vao response truoc khi tra
     * ve (2 buoc RIENG, khong chung transaction - xem Javadoc TaskApplicationService.confirm()/
     * BookingFacade.requestEscrowCheckoutLink()). task.assignTo()/cascade REJECTED_AUTO cac ung
     * vien con lai CHUA xay ra o day nua - doi den khi Poster thanh toan xong that (webhook PayOS,
     * xem TaskApplicationService.finalizeAfterEscrowHeld()).
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - CHI goi requestEscrowCheckoutLink() cho
     * FULL_ESCROW. FEE_ONLY_ESCROW (luong "tra tien mat") booking da CONFIRMED thang, KHONG co
     * escrow hold nao de xin link - goi se nem BusinessException(PAY-404-ESCROW_NOT_FOUND) va lam
     * hong ca response du phan "Chon nguoi nay" da thanh cong that su.
     */
    @PostMapping("/{taskId}/applications/{applicationId}/confirm")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<ConfirmApplicationResponse> confirm(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @PathVariable UUID applicationId,
            @Valid @RequestBody ConfirmApplicationRequest request) {
        ConfirmApplicationResponse result = applicationService.confirm(principal.accountId(), taskId, applicationId,
                request.paymentMethod());
        if (result.paymentMethod() != PaymentMethod.FULL_ESCROW) {
            return ApiResponse.ok(result, "Đã giao việc cho Tasker này.");
        }
        String checkoutUrl = bookingFacade.requestEscrowCheckoutLink(applicationId).checkoutUrl();
        return ApiResponse.ok(result.withCheckoutUrl(checkoutUrl),
                "Vui lòng thanh toán để xác nhận chọn Tasker này.");
    }

    /**
     * Poster xin lai link thanh toan PayOS cho escrow dang PENDING cua application nay - dung khi
     * checkoutUrl tra ve luc confirm() bi null (loi tam thoi PayOS) hoac Poster tai lai trang,
     * thoat roi quay lai sau. Idempotent, an toan goi nhieu lan.
     */
    @PostMapping("/{taskId}/applications/{applicationId}/escrow-checkout-link")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BookingSummary> requestEscrowCheckoutLink(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.requestEscrowCheckoutLink(principal.accountId(), taskId, applicationId));
    }

    /**
     * Tra nguoc bookingId -> taskId/applicationId - dung boi trang landing FE bat PayOS dieu
     * huong ve sau thanh toan/huy (chi co bookingId trong query string, xem Javadoc
     * TaskApplicationService.resolveBookingRedirect()).
     *
     * <p>Addendum (sua bug 2026-10-16) - mo them cho TASKER (truoc day chi TASK_POSTER) vi landing
     * page phi nen tang (/payment/platform-fee-return, luong tra tien mat) do chinh Tasker thanh
     * toan, khong phai Poster - ownership that su van duoc kiem lai trong service (posterId HOAC
     * taskerId cua booking).
     */
    @GetMapping("/applications/by-booking/{bookingId}")
    @PreAuthorize("hasAnyRole('TASK_POSTER', 'TASKER')")
    public ApiResponse<BookingRedirectResponse> resolveBookingRedirect(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID bookingId) {
        return ApiResponse.ok(applicationService.resolveBookingRedirect(principal.accountId(), bookingId));
    }

    /** Poster tu choi mot ung vien. */
    @PostMapping("/{taskId}/applications/{applicationId}/reject")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<TaskApplicationResponse> reject(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.reject(principal.accountId(), taskId, applicationId),
                "Đã từ chối ứng viên này.");
    }

    /**
     * Poster moi truc tiep mot Tasker nhan cong viec (UC09, Round B5) - xem Javadoc
     * TaskApplicationService.invite() ve cac gate chong spam loi moi.
     */
    @PostMapping("/{taskId}/invitations")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<TaskApplicationResponse> invite(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID taskId, @Valid @RequestBody InviteTaskerRequest request) {
        return ApiResponse.ok(applicationService.invite(principal.accountId(), taskId, request), "Đã gửi lời mời.");
    }

    /** Tasker nhan mot loi moi truc tiep dang cho (INVITED). */
    @PostMapping("/{taskId}/invitations/{applicationId}/accept")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> acceptInvite(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.acceptInvite(principal.accountId(), taskId, applicationId),
                "Đã nhận lời mời.");
    }

    /**
     * Poster tu thu hoi mot loi moi Tasker chua phan hoi (INVITED -> INVITE_REVOKED, tinh nang
     * moi 2026-11-16) - KHONG chan moi lai nguoi do sau nay, xem Javadoc
     * TaskApplicationService.revokeInvite().
     */
    @PostMapping("/{taskId}/invitations/{applicationId}/revoke")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<TaskApplicationResponse> revokeInvite(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.revokeInvite(principal.accountId(), taskId, applicationId),
                "Đã thu hồi lời mời.");
    }

    /** Tasker tu choi mot loi moi truc tiep dang cho (INVITED) - chan moi lai vinh vien cho cung task nay. */
    @PostMapping("/{taskId}/invitations/{applicationId}/decline")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<TaskApplicationResponse> declineInvite(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID taskId,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.declineInvite(principal.accountId(), taskId, applicationId),
                "Đã từ chối lời mời.");
    }

    /**
     * Tong hop tien cua 1 application (chi phi chot ban dau + cac batch phat sinh + so sanh voi
     * so dang tam giu) - ca Poster va Tasker cua don do xem duoc, khong @PreAuthorize theo role
     * (kiem tra quyen o service, cung nguyen tac voi getPriceHistory).
     */
    @GetMapping("/applications/{applicationId}/extra-costs/summary")
    public ApiResponse<ExtraCostMoneySummaryResponse> getExtraCostSummary(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(extraCostService.getSummary(principal.accountId(), applicationId));
    }

    /** Tasker dang 1 batch chi phi phat sinh moi - xem Javadoc TaskExtraCostService.submit(). */
    @PostMapping("/applications/{applicationId}/extra-costs")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<ExtraCostMoneySummaryResponse> submitExtraCost(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody SubmitExtraCostBatchRequest request) {
        return ApiResponse.ok(
                extraCostService.submit(principal.accountId(), applicationId, request.note(), request.items()),
                "Đã đăng chi phí phát sinh.");
    }

    /**
     * Tasker tu thu hoi mot batch chi phi phat sinh do chinh minh dang - dang cho duyet (PENDING,
     * body tuy chon) hoac da duoc duyet khoang gia (APPROVED, body BAT BUOC co reasonCode - yeu
     * cau nguoi dung 2026-10-29, xem Javadoc TaskExtraCostService.withdraw()). body co the null
     * (khong @Valid - cac rang buoc bat buoc tuy trang thai batch duoc kiem tra o service, khong
     * the khai bao @NotNull tinh o DTO).
     */
    @PostMapping("/applications/{applicationId}/extra-costs/{batchId}/withdraw")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<ExtraCostMoneySummaryResponse> withdrawExtraCost(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID batchId, @RequestBody(required = false) WithdrawExtraCostBatchRequest request) {
        var reasonCode = request != null ? request.reasonCode() : null;
        var reasonNote = request != null ? request.reasonNote() : null;
        return ApiResponse.ok(
                extraCostService.withdraw(principal.accountId(), applicationId, batchId, reasonCode, reasonNote),
                "Đã thu hồi khoản chi phí phát sinh.");
    }

    /** Poster dong y mot batch chi phi phat sinh dang cho duyet. */
    @PostMapping("/applications/{applicationId}/extra-costs/{batchId}/approve")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<ExtraCostMoneySummaryResponse> approveExtraCost(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID batchId) {
        return ApiResponse.ok(extraCostService.approve(principal.accountId(), applicationId, batchId),
                "Đã đồng ý khoản chi phí phát sinh.");
    }

    /** Poster tu choi mot batch chi phi phat sinh dang cho duyet. */
    @PostMapping("/applications/{applicationId}/extra-costs/{batchId}/reject")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<ExtraCostMoneySummaryResponse> rejectExtraCost(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID batchId) {
        return ApiResponse.ok(extraCostService.reject(principal.accountId(), applicationId, batchId),
                "Đã từ chối khoản chi phí phát sinh.");
    }

    /**
     * Tasker xac nhan gia THUC TE sau khi da di mua, kem anh hoa don - chi goi duoc khi batch
     * dang APPROVED va chua qua han 6h (yeu cau nguoi dung 2026-10-29, xem Javadoc
     * TaskExtraCostService.confirmPrice()).
     */
    @PostMapping("/applications/{applicationId}/extra-costs/{batchId}/confirm-price")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<ExtraCostMoneySummaryResponse> confirmExtraCostPrice(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @PathVariable UUID batchId, @Valid @RequestBody ConfirmExtraCostPriceRequest request) {
        return ApiResponse.ok(
                extraCostService.confirmPrice(principal.accountId(), applicationId, batchId, request),
                "Đã xác nhận giá thực tế.");
    }

    /** Poster bam "Nap" - tao phien PayOS that cho du so phai tra sau khi cac batch da duyet tang len. */
    @PostMapping("/applications/{applicationId}/extra-costs/top-up")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<ExtraCostMoneySummaryResponse> topUpExtraCost(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(extraCostService.topUp(principal.accountId(), applicationId), "Đã thanh toán.");
    }

    /**
     * Tasker bam "Bat dau di chuyen" (2026-10-07) - Booking chuyen CONFIRMED -> MOVING, Poster
     * nhan 1 SYSTEM message qua Chat va thay vi tri Tasker live qua WebSocket tu day. Khong
     * @PreAuthorize rieng quyen so huu booking (kiem tra o BookingFacade qua actingTaskerId) -
     * chi can dung role TASKER, cung pattern voi report-done/confirm-complete da co.
     */
    @PostMapping("/applications/{applicationId}/booking/start-moving")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> startBookingMoving(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.startBookingMoving(applicationId, principal.accountId()),
                "Đã bắt đầu di chuyển.");
    }

    /** Tasker bam "Toi da den noi" (2026-10-07) - Booking chuyen MOVING -> ARRIVED. */
    @PostMapping("/applications/{applicationId}/booking/arrived")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> markBookingArrived(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.markBookingArrived(applicationId, principal.accountId()),
                "Đã báo đã đến nơi.");
    }

    /** Tasker bam "Bat dau lam" (2026-10-07) - Booking chuyen ARRIVED -> WORKING. */
    @PostMapping("/applications/{applicationId}/booking/start-working")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> startBookingWorking(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.startBookingWorking(applicationId, principal.accountId()),
                "Đã bắt đầu làm.");
    }

    /**
     * Tasker tu huy giua chung khi dang MOVING/ARRIVED/WORKING vi ly do ca nhan (V152, 2026-12-17,
     * quyet dinh nguoi dung) - CANCELLED truc tiep, ghi vi pham cho chinh Tasker nay (xem Javadoc
     * BookingFacade.cancelMidJobByTasker()). Cung pattern 2 buoc voi cancelBooking().
     */
    @PostMapping("/applications/{applicationId}/booking/cancel-mid-job")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> cancelBookingMidJob(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        BookingSummary summary = applicationService.cancelBookingMidJob(applicationId, principal.accountId());
        try {
            bookingFacade.payoutCancellationRefund(applicationId);
        } catch (BusinessException e) {
            log.warn("Hoan tien tu dong cho Poster loi sau khi Tasker tu huy giua chung applicationId={}: {}",
                    applicationId, e.getMessage());
        }
        return ApiResponse.ok(summary, "Đã huỷ lịch hẹn.");
    }

    /**
     * Tasker gui vi tri hien tai (2026-10-07) - goi dinh ky tu luc MOVING, dung de Poster thay
     * marker di chuyen live qua WebSocket (xem BookingLocationPublisher).
     */
    @PatchMapping("/applications/{applicationId}/booking/location")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> updateBookingTaskerLocation(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody UpdateBookingLocationRequest request) {
        return ApiResponse.ok(applicationService.updateBookingTaskerLocation(applicationId, principal.accountId(),
                request.lat(), request.lng()));
    }

    /**
     * Tasker bao da lam xong viec (2026-10-05) - Booking chuyen AWAITING_CONFIRMATION, cho
     * Poster kiem tra va xac nhan. Khong @PreAuthorize rieng quyen so huu booking (kiem tra o
     * BookingFacade qua actingTaskerId) - chi can dung role TASKER.
     */
    @PostMapping("/applications/{applicationId}/booking/report-done")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> reportBookingDone(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.reportBookingDone(applicationId, principal.accountId()),
                "Đã báo công việc hoàn tất, chờ người đăng xác nhận.");
    }

    /**
     * Poster xac nhan cong viec da hoan tat (2026-10-05) - Booking VA Task cung chuyen
     * COMPLETED, dong thoi giai ngan THAT cho Tasker (2026-10-07, xem Javadoc
     * BookingFacade.confirmCompletion()). Tu Checkpoint 8 (2026-10-12, quyet dinh nguoi dung) goi
     * them BUOC 2 ngay sau: BookingFacade.payoutReleasedEarnings() - tu dong chi tra THAT cho
     * Tasker qua PayOS payout ngay luc nay, KHONG con cho Tasker tu bam "Rut tien" (tranh giu so
     * du de Tasker tu quyet dinh rut luc nao - diem mau chot de khong bi xem la vi dien tu). Loi
     * o buoc 2 (PayOS tam thoi khong kha dung) bi BAT va CHI log canh bao - KHONG duoc chan phan
     * hoi thanh cong cho Poster, vi viec "xac nhan hoan tat" cua HO da thuc su xong; tien da duoc
     * PaymentFacadeImpl.payoutReleasedEarnings() hoan lai an toan vao vi Tasker, co the thu lai
     * sau qua PaymentWithdrawReconciliationJob hoac goi lai endpoint rut tien thu cong. Danh gia
     * hai chieu van ngoai pham vi - xem PostAssignmentFlow.tsx.
     */
    @PostMapping("/applications/{applicationId}/booking/confirm-complete")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BookingSummary> confirmBookingCompletion(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        BookingSummary summary = applicationService.confirmBookingCompletion(applicationId, principal.accountId());
        try {
            bookingFacade.payoutReleasedEarnings(applicationId);
        } catch (BusinessException e) {
            log.warn("Chi tra tu dong cho Tasker loi sau khi xac nhan hoan tat applicationId={}: {}", applicationId,
                    e.getMessage());
        }
        return ApiResponse.ok(summary, "Đã xác nhận hoàn tất công việc.");
    }

    /**
     * Poster huy 1 lich hen dang CONFIRMED truoc gio hen >= nguong
     * AdminFacade.getBookingCancellationWindowHours() (tinh nang moi 2026-11-11, quyet dinh
     * nguoi dung) - cung pattern 2 buoc voi confirmBookingCompletion(): BUOC 1
     * (applicationService.cancelBooking()) doi trang thai Booking/Task/escrow trong transaction,
     * BUOC 2 (bookingFacade.payoutCancellationRefund()) goi PayOS payout hoan tien NGOAI
     * transaction, loi bi BAT va CHI log canh bao (tien van an toan - EscrowRefundPayoutJob se tu
     * retry, xem Javadoc PaymentFacadeImpl.payoutEscrowRefund()).
     */
    @PostMapping("/applications/{applicationId}/booking/cancel")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BookingSummary> cancelBooking(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        BookingSummary summary = applicationService.cancelBooking(applicationId, principal.accountId());
        try {
            bookingFacade.payoutCancellationRefund(applicationId);
        } catch (BusinessException e) {
            log.warn("Hoan tien tu dong cho Poster loi sau khi huy lich hen applicationId={}: {}", applicationId,
                    e.getMessage());
        }
        return ApiResponse.ok(summary, "Đã huỷ lịch hẹn.");
    }

    /**
     * Poster bam "Huy booking" vi Tasker khong den gio hen (V152, 2026-12-17, quyet dinh nguoi
     * dung) - cho phep ngay sau khi qua scheduledAt (KHONG cho den het cua so tu dong huy cua he
     * thong, xem Javadoc BookingFacade.cancelForNoShowByPoster()). Cung pattern 2 buoc voi
     * cancelBooking().
     */
    @PostMapping("/applications/{applicationId}/booking/cancel-no-show")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BookingSummary> cancelBookingForNoShow(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        BookingSummary summary = applicationService.cancelBookingForNoShow(applicationId, principal.accountId());
        try {
            bookingFacade.payoutCancellationRefund(applicationId);
        } catch (BusinessException e) {
            log.warn("Hoan tien tu dong cho Poster loi sau khi huy vi Tasker khong den gio hen applicationId={}: {}",
                    applicationId, e.getMessage());
        }
        return ApiResponse.ok(summary, "Đã huỷ lịch hẹn vì Tasker không đến đúng giờ hẹn.");
    }

    /**
     * Ca Poster lan Tasker xem trang thai thanh toan THAT cua booking nay - dung de FE poll (5s)
     * cho toi khi settled=true thi moi tick buoc "Thanh toan" va mo khoa buoc "Danh gia", xem
     * Javadoc TaskApplicationService.getPayoutStatus().
     */
    @GetMapping("/applications/{applicationId}/booking/payout-status")
    @PreAuthorize("hasAnyRole('TASK_POSTER', 'TASKER')")
    public ApiResponse<BookingPayoutStatusResponse> getPayoutStatus(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.getPayoutStatus(applicationId, principal.accountId()));
    }

    /**
     * Tasker xem nghia vu nop phi nen tang cho booking tra tien mat (PaymentMethod.FEE_ONLY_ESCROW,
     * quyet dinh nguoi dung 2026-10-15) - rong (tra null) neu booking nay la FULL_ESCROW hoac chua
     * nghiem thu xong, xem Javadoc TaskApplicationService.getPlatformFeeObligation().
     */
    @GetMapping("/applications/{applicationId}/booking/platform-fee")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<PlatformFeeObligationSummary> getPlatformFeeObligation(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(
                applicationService.getPlatformFeeObligation(applicationId, principal.accountId()).orElse(null));
    }

    /** Tasker bam "Thanh toan" cho nghia vu phi nen tang - xin checkoutUrl PayOS, xem Javadoc TaskApplicationService.requestPlatformFeeObligationCheckoutLink(). */
    @PostMapping("/applications/{applicationId}/booking/platform-fee/checkout-link")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<PlatformFeeObligationSummary> requestPlatformFeeObligationCheckoutLink(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService
                .requestPlatformFeeObligationCheckoutLink(applicationId, principal.accountId()).orElse(null));
    }

    /** Tasker nop ket qua lam lai (2026-11-09) - Booking van IN_REWORK, mo cua so 48h cho Poster nghiem thu. */
    @PostMapping("/applications/{applicationId}/booking/rework/submit")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<BookingSummary> submitBookingRework(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @Valid @RequestBody SubmitReworkRequest request) {
        return ApiResponse.ok(applicationService.submitRework(applicationId, principal.accountId(),
                request.checkedItems(), request.note(), request.attachmentFileUrls()), "Đã nộp kết quả làm lại.");
    }

    /** Poster xac nhan lam lai dat yeu cau (2026-11-09) - Booking IN_REWORK -> COMPLETED. */
    @PostMapping("/applications/{applicationId}/booking/rework/confirm")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BookingSummary> confirmBookingRework(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId) {
        return ApiResponse.ok(applicationService.confirmRework(applicationId, principal.accountId()),
                "Đã xác nhận kết quả làm lại.");
    }

    /** Poster tu choi ket qua lam lai (2026-11-09) - mo lai khieu nai sang phan xu vong 2, Booking van IN_REWORK. */
    @PostMapping("/applications/{applicationId}/booking/rework/reject")
    @PreAuthorize("hasRole('TASK_POSTER')")
    public ApiResponse<BookingSummary> rejectBookingRework(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID applicationId, @Valid @RequestBody RejectReworkRequest request) {
        return ApiResponse.ok(applicationService.rejectRework(applicationId, principal.accountId(), request.reason()),
                "Đã mở lại khiếu nại để Admin phân xử.");
    }

    /** Xin presigned URL de Tasker tu tai 1 anh minh chung chi phi phat sinh len S3. */
    @PostMapping("/applications/{applicationId}/extra-cost-images/upload-url")
    @PreAuthorize("hasRole('TASKER')")
    public ApiResponse<ExtraCostImageUploadUrlResponse> createExtraCostImageUploadUrl(
            @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable UUID applicationId,
            @Valid @RequestBody ExtraCostImageUploadUrlRequest request) {
        return ApiResponse.ok(extraCostImageUploadService.createUploadUrl(applicationId, request));
    }
}
