package vn.taskconnect.task.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatAudience;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatMessageType;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.chat.api.PendingRescheduleProposal;
import vn.taskconnect.chat.api.ProposalStatus;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.common.geo.GeoUtils;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.api.dto.PlatformFeeObligationSummary;
import vn.taskconnect.payment.api.dto.WithdrawRequestSummary;
import vn.taskconnect.task.api.TaskApplicationEventType;
import vn.taskconnect.task.api.TaskApplicationInitiator;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.event.EscrowPaymentExpiredEvent;
import vn.taskconnect.task.api.event.TaskApplicationCreatedEvent;
import vn.taskconnect.task.api.event.TaskApplicationRejectedAutoEvent;
import vn.taskconnect.task.api.event.TaskApplicationRejectedEvent;
import vn.taskconnect.task.api.event.TaskApplicationWithdrawnEvent;
import vn.taskconnect.task.api.event.TaskAssignedEvent;
import vn.taskconnect.task.api.event.TaskInviteAcceptedEvent;
import vn.taskconnect.task.api.event.TaskInviteCreatedEvent;
import vn.taskconnect.task.api.event.TaskInviteDeclinedEvent;
import vn.taskconnect.task.api.event.TaskInviteExpiredEvent;
import vn.taskconnect.task.api.event.TaskInviteRevokedEvent;
import vn.taskconnect.task.api.event.TaskTimeReconfirmedEvent;
import vn.taskconnect.task.dto.request.ApplyToTaskRequest;
import vn.taskconnect.task.dto.request.InquireRequest;
import vn.taskconnect.task.dto.request.InviteTaskerRequest;
import vn.taskconnect.task.dto.response.BookingRedirectResponse;
import vn.taskconnect.task.dto.response.ConfirmApplicationResponse;
import vn.taskconnect.task.dto.response.EarningLedgerEntryResponse;
import vn.taskconnect.task.dto.response.MyApplicationResponse;
import vn.taskconnect.task.dto.response.BookingPayoutStatusResponse;
import vn.taskconnect.task.dto.response.MyPlatformFeeObligationResponse;
import vn.taskconnect.task.dto.response.ScheduleConflictResponse;
import vn.taskconnect.task.dto.response.TaskApplicationEventResponse;
import vn.taskconnect.task.dto.response.TaskApplicationResponse;
import vn.taskconnect.task.dto.response.TaskFeedItemResponse;
import vn.taskconnect.task.dto.response.TaskPriceHistoryEntryResponse;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplicantReadState;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.entity.TaskApplicationEvent;
import vn.taskconnect.task.api.TaskEditableField;
import vn.taskconnect.task.entity.TaskEditChange;
import vn.taskconnect.task.entity.TaskEditEvent;
import vn.taskconnect.task.entity.TaskImage;
import vn.taskconnect.task.entity.TaskPriceHistory;
import vn.taskconnect.task.repository.TaskApplicantReadStateRepository;
import vn.taskconnect.task.repository.TaskApplicationEventRepository;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskEditChangeRepository;
import vn.taskconnect.task.repository.TaskEditEventRepository;
import vn.taskconnect.task.repository.TaskImageRepository;
import vn.taskconnect.task.repository.TaskPriceHistoryRepository;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;
import vn.taskconnect.user.api.dto.TaskerLocationSummary;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Nghiep vu tim/ung tuyen cong viec (UC09/UC10/UC11/UC16) va Poster xac nhan Tasker (UC11 -
 * viet lai hoan toan tu Round B4 theo TaskConnect_Chat_ImplementationSpec.md muc 7, tao
 * booking-lite that qua BookingFacade). Muc don gian: browse chi loc theo trang thai OPEN +
 * danh muc + tu khoa, chua dung Redis Geo/ban kinh (OQ-02 con MO), khong tra diem uy
 * tin/khoang cach (xem TaskFeedItemResponse). Tu Round B2 them phu thuoc ChatFacade (Task ->
 * Chat, xem 10-module-boundary.md) de mo/dong kenh chat dong bo voi vong doi don ung tuyen; tu
 * Round B4 them BookingFacade (tao booking-lite) va AdminFacade (doc ty le phi xem truoc).
 */
@Service
public class TaskApplicationService {

    private final TaskRepository taskRepository;
    private final TaskImageRepository imageRepository;
    private final TaskApplicationRepository applicationRepository;
    private final TaskPriceHistoryRepository priceHistoryRepository;
    private final TaskApplicationEventRepository applicationEventRepository;
    private final TaskApplicantReadStateRepository applicantReadStateRepository;
    private final TaskEditEventRepository editEventRepository;
    private final TaskEditChangeRepository editChangeRepository;
    private final UserFacade userFacade;
    private final ChatFacade chatFacade;
    private final BookingFacade bookingFacade;
    private final AdminFacade adminFacade;
    private final PaymentFacade paymentFacade;
    private final TaskExtraCostService extraCostService;
    private final ComplaintFacade complaintFacade;
    private final ApplicationReconfirmReasonResolver reconfirmReasonResolver;
    private final TaskScheduleGuard scheduleGuard;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public TaskApplicationService(TaskRepository taskRepository, TaskImageRepository imageRepository,
            TaskApplicationRepository applicationRepository, TaskPriceHistoryRepository priceHistoryRepository,
            TaskApplicationEventRepository applicationEventRepository,
            TaskApplicantReadStateRepository applicantReadStateRepository, TaskEditEventRepository editEventRepository,
            TaskEditChangeRepository editChangeRepository,
            UserFacade userFacade, ChatFacade chatFacade, BookingFacade bookingFacade, AdminFacade adminFacade,
            PaymentFacade paymentFacade, TaskExtraCostService extraCostService, ComplaintFacade complaintFacade,
            ApplicationReconfirmReasonResolver reconfirmReasonResolver, TaskScheduleGuard scheduleGuard,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.reconfirmReasonResolver = reconfirmReasonResolver;
        this.scheduleGuard = scheduleGuard;
        this.taskRepository = taskRepository;
        this.imageRepository = imageRepository;
        this.applicationRepository = applicationRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.applicationEventRepository = applicationEventRepository;
        this.applicantReadStateRepository = applicantReadStateRepository;
        this.editEventRepository = editEventRepository;
        this.editChangeRepository = editChangeRepository;
        this.userFacade = userFacade;
        this.chatFacade = chatFacade;
        this.bookingFacade = bookingFacade;
        this.adminFacade = adminFacade;
        this.paymentFacade = paymentFacade;
        this.extraCostService = extraCostService;
        this.complaintFacade = complaintFacade;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Feed cong viec dang OPEN cho Tasker duyet, loc tuy chon theo danh muc va tu khoa (khop
     * khong phan biet hoa/thuong trong title). Khong sap theo khoang cach (xem Javadoc class).
     * Loai tru viec do chinh taskerId dang goi tu dang (1 tai khoan co the mang ca 2 vai tro
     * Poster/Tasker, xem 01-domain-glossary.md) - khong ai duoc thay/ung tuyen viec cua chinh
     * minh trong feed, dung ca cho apply() (CANNOT_APPLY_OWN_TASK). Tu 2026-09-19 loai them viec
     * ma taskerId dang co don o BLOCKING_APPLICATION_STATUSES (da ung tuyen/dang cho phan hoi,
     * hoac tung bi DECLINED/REJECTED) - dung chinh dinh nghia voi requireNoBlockingApplication
     * de feed nhat quan voi rule "khong the ung tuyen lai".
     */
    @Transactional(readOnly = true)
    public List<TaskFeedItemResponse> browseOpenTasks(UUID taskerId, UUID categoryId, String keyword) {
        List<Task> tasks = categoryId != null
                ? taskRepository.findByStatusAndCategoryIdOrderByCreatedAtDesc(TaskStatus.OPEN, categoryId)
                : taskRepository.findByStatusOrderByCreatedAtDesc(TaskStatus.OPEN);
        Set<UUID> blockedTaskIds = applicationRepository
                .findByTaskerIdAndStatusIn(taskerId, BLOCKING_APPLICATION_STATUSES).stream()
                .map(TaskApplication::getTaskId).collect(Collectors.toSet());
        // Viec da qua gio hen khong con hien trong feed (2026-11-13) - cho het an han roi tu EXPIRED.
        Instant now = clock.instant();
        tasks = tasks.stream()
                .filter(task -> !task.getPosterId().equals(taskerId) && !blockedTaskIds.contains(task.getId())
                        && (task.getScheduledAt() == null || task.getScheduledAt().isAfter(now)))
                .toList();
        if (keyword != null && !keyword.isBlank()) {
            String needle = keyword.trim().toLowerCase(Locale.ROOT);
            tasks = tasks.stream().filter(task -> task.getTitle().toLowerCase(Locale.ROOT).contains(needle)).toList();
        }
        if (tasks.isEmpty()) {
            return List.of();
        }
        // Viec gap len dau feed (2026-11-15) - sort on dinh nen trong tung nhom van giu thu tu moi nhat truoc.
        tasks = tasks.stream().sorted(java.util.Comparator.comparing((Task t) -> !t.isUrgent())).toList();
        Map<UUID, String> categoryNameById = activeCategoryNameById();
        Map<UUID, List<String>> imageUrlsByTaskId = imageUrlsByTaskId(tasks.stream().map(Task::getId).toList());
        // Doc toa do ho so 1 lan cho ca danh sach (khong phai moi task), cung mau voi
        // listMyApplications() - rong neu Tasker chua khai bao toa do, luc do distanceKm tra ve
        // null cho moi dong (xem Javadoc TaskFeedItemResponse.distanceKm).
        Optional<TaskerLocationSummary> ownLocation = userFacade.findOwnLocation(taskerId);
        return tasks.stream().map(task -> toFeedItem(task, categoryNameById.get(task.getCategoryId()),
                imageUrlsByTaskId.getOrDefault(task.getId(), List.of()), ownLocation)).toList();
    }

    /**
     * Chi tiet 1 cong viec dang OPEN cho Tasker xem - dung khi vao thang URL /tim-viec/{id}.
     * Viec cua chinh taskerId dang goi, hoac viec taskerId dang bi chan boi
     * BLOCKING_APPLICATION_STATUSES, coi nhu khong tim thay, dong bo voi viec bi loai khoi feed
     * (xem Javadoc browseOpenTasks).
     */
    @Transactional(readOnly = true)
    public TaskFeedItemResponse getOpenTaskForBrowse(UUID taskerId, UUID taskId) {
        Task task = taskRepository.findByIdAndStatus(taskId, TaskStatus.OPEN)
                .filter(candidate -> !candidate.getPosterId().equals(taskerId))
                // Dong bo voi feed: viec qua gio hen coi nhu khong con de xem/ung tuyen (2026-11-13).
                .filter(candidate -> candidate.getScheduledAt() == null || candidate.getScheduledAt().isAfter(clock.instant()))
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (!applicationRepository.findByTaskIdAndTaskerIdAndStatusIn(taskId, taskerId, BLOCKING_APPLICATION_STATUSES)
                .isEmpty()) {
            throw new BusinessException(ErrorCode.TASK_NOT_FOUND);
        }
        String categoryName = activeCategoryNameById().get(task.getCategoryId());
        List<String> imageUrls = imageRepository.findByTaskIdOrderByDisplayOrderAsc(taskId).stream()
                .map(TaskImage::getImageUrl).toList();
        return toFeedItem(task, categoryName, imageUrls, userFacade.findOwnLocation(taskerId));
    }

    /**
     * Tasker gui don ung tuyen. Chan: task khong ton tai/khong OPEN (TASK_NOT_OPEN), tu ung
     * tuyen viec cua chinh minh (CANNOT_APPLY_OWN_TASK), dang co don ACTIVE hoac tung bi
     * DECLINED/REJECTED cho cap task+tasker nay (xem requireNoBlockingApplication - tu Round B5
     * sua lai theo dac ta muc 8 ban cap nhat, khong con UNIQUE(task_id, tasker_id) o DB nua, xem
     * V33__drop_unique_task_applications_task_tasker.sql). Tu 2026-09-30 (yeu cau nguoi dung):
     * Tasker chon "De nghi mot muc khac" o form ung tuyen (proposedPrice khac null) thi
     * priceReason BAT BUOC (PRICE_REASON_REQUIRED neu rong) va don duoc mo kenh chat ngay kem 1
     * PRICE_PROPOSAL, y het luong Poster moi truc tiep kem gia (xem invite() ben duoi) - don van
     * PENDING binh thuong, KHONG cho vao proposedPrice (cot do chi phan anh gia da chot qua
     * chat). Khong chon "De nghi mot muc khac" (proposedPrice null) thi giu nguyen luong cu,
     * khong mo kenh chat gi ca.
     *
     * <p>Addendum (Checkpoint 8, quyet dinh nguoi dung) - Tasker PHAI co tai khoan ngan hang da
     * lien ket VERIFIED (dung ten KYC) truoc khi duoc ung tuyen bat ky viec nao. Day la buoc chan
     * SOM nhat (tot hon cho UX so voi cho den luc Poster xac nhan moi bao loi) de dam bao khi
     * viec hoan tat, he thong co the tu dong chi tra NGAY ma khong can Tasker tu bam "Rut tien" -
     * tranh viec giu so du cho Tasker tu quyet dinh rut luc nao, dieu co the bi xem la vi dien tu.
     */
    @Transactional
    public TaskApplicationResponse apply(UUID taskerId, UUID taskId, ApplyToTaskRequest request) {
        if (!paymentFacade.hasVerifiedBankAccount(taskerId)) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED_FOR_APPLY);
        }
        // Chan ung tuyen viec moi neu con no phi nen tang qua han (luong "tra tien mat", quyet
        // dinh nguoi dung 2026-10-15) - xem Javadoc PaymentFacade.hasOverdueFeeObligation().
        if (paymentFacade.hasOverdueFeeObligation(taskerId)) {
            throw new BusinessException(ErrorCode.PLATFORM_FEE_OVERDUE);
        }
        // Chan ung tuyen neu con no hoan tien khieu nai qua han, hoac dang trong thoi gian bi che tai
        // (giveVerdict() co sanctionDays > 0) - xem Javadoc PaymentFacade.hasOverdueRefundObligation()/
        // UserFacade.isSanctioned().
        if (paymentFacade.hasOverdueRefundObligation(taskerId)) {
            throw new BusinessException(ErrorCode.REFUND_OBLIGATION_OVERDUE);
        }
        if (userFacade.isSanctioned(taskerId)) {
            throw new BusinessException(ErrorCode.TASKER_SANCTIONED_FOR_APPLY);
        }
        Task task = requireOpenTaskForNewApplication(taskerId, taskId);
        if (request.proposedPrice() != null && (request.priceReason() == null || request.priceReason().isBlank())) {
            throw new BusinessException(ErrorCode.PRICE_REASON_REQUIRED);
        }
        TaskApplication application = TaskApplication.submit(UUID.randomUUID(), taskId, taskerId,
                request.proposedArrivalText(), request.message(), clock.instant());
        applicationRepository.save(application);
        applicationEventRepository.save(
                TaskApplicationEvent.created(UUID.randomUUID(), application.getId(), application.getCreatedAt()));
        if (request.proposedPrice() != null) {
            chatFacade.openChannelForApplyWithPriceProposal(application.getId(), taskerId,
                    ChatSystemMessages.taskerAppliedWithPriceProposal(resolveDisplayName(taskerId)),
                    request.proposedPrice(), request.priceReason(), clock.instant());
        }
        // Bao Poster biet vua co ung vien moi (UC17, xem ADR-005) - khong bao cho luong createInquiry()/
        // invite() (hoi them/moi truc tiep khong phai "co nguoi ung tuyen" theo dung nghia mockup).
        eventPublisher.publishEvent(new TaskApplicationCreatedEvent(application.getId(), taskId,
                task.getPosterId(), taskerId));
        return toApplicationResponse(application);
    }

    /**
     * Liet ke cac viec Tasker da duoc chon co gio hen trung voi viec {@code taskId} - FE goi truoc khi
     * ung tuyen (ca ung tuyen thang lan ung tuyen sau khi hoi them) de hien dialog canh bao mem
     * (2026-11-05). Chi doc, khong chan gi; chan hang nam o confirm(). Tra rong neu viec chua co gio
     * hen hoac khong co viec trung. Nem TASK_NOT_FOUND neu viec khong ton tai.
     */
    @Transactional(readOnly = true)
    public List<ScheduleConflictResponse> listScheduleConflicts(UUID taskerId, UUID taskId) {
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        List<BookingSummary> conflicts = bookingFacade.findScheduleConflicts(taskerId, task.getScheduledAt(), taskId);
        if (conflicts.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> titles = taskRepository
                .findAllById(conflicts.stream().map(BookingSummary::taskId).toList()).stream()
                .collect(Collectors.toMap(Task::getId, Task::getTitle));
        return conflicts.stream()
                .map(b -> new ScheduleConflictResponse(b.taskId(), titles.getOrDefault(b.taskId(), ""), b.scheduledAt()))
                .toList();
    }

    /**
     * Poster bam "Chon nguoi nay" - kiem tra NHANH ung vien nay co trung gio voi viec khac da nhan khong, de FE
     * bao loi ngay (toast) thay vi mo dialog chon phuong thuc thanh toan roi moi bi chan o confirm() (2026-11-08).
     * Cung dieu kien chan voi confirm(): nem TASKER_SCHEDULE_CONFLICT neu trung gio. Chi doc, khong doi trang thai;
     * viec chua co gio hen thi bo qua (MISSING_SCHEDULED_AT do FE/confirm() bao rieng).
     */
    @Transactional(readOnly = true)
    public void assertCandidateSelectable(UUID posterId, UUID taskId, UUID applicationId) {
        Task task = requireOwnedTask(posterId, taskId);
        TaskApplication target = applicationRepository.findByIdAndTaskId(applicationId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        // Cung rang buoc gio hen nhu confirm() (2026-11-13) - bao som de Poster doi gio truoc khi mo dialog thanh toan.
        if (task.getStatus() == TaskStatus.OPEN) {
            scheduleGuard.requireLeadTime(task.getScheduledAt(), clock.instant());
        }
        if (task.getScheduledAt() != null
                && !bookingFacade.findScheduleConflicts(target.getTaskerId(), task.getScheduledAt(), taskId).isEmpty()) {
            throw new BusinessException(ErrorCode.TASKER_SCHEDULE_CONFLICT);
        }
    }

    /**
     * Tasker bam "Nhan tin hoi them" (UC16 muc 2) - tao don INQUIRING roi TU DONG mo kenh chat
     * kem SYSTEM message va chinh cau hoi cua Tasker lam tin nhan dau tien, CUNG 1 transaction
     * (khac apply()/luong ung tuyen thang: kenh o do chi lazy-create khi thuc su bam Gui trong
     * khung chat, xem dac ta muc 2). Cung dieu kien mo dau nhu apply() (task phai OPEN, khong
     * tu hoi cong viec cua chinh minh, khong dang bi chan boi requireNoBlockingApplication).
     */
    @Transactional
    public TaskApplicationResponse createInquiry(UUID taskerId, UUID taskId, InquireRequest request) {
        requireOpenTaskForNewApplication(taskerId, taskId);
        TaskApplication application = TaskApplication.inquire(UUID.randomUUID(), taskId, taskerId,
                request.message(), clock.instant());
        applicationRepository.save(application);
        String taskerName = resolveDisplayName(taskerId);
        chatFacade.openChannelWithFirstInquiryMessage(application.getId(), taskerId,
                ChatSystemMessages.taskerInquiring(taskerName), request.message(), application.getCreatedAt());
        return toApplicationResponse(application);
    }

    /**
     * Tasker tu rut mot don dang PENDING ("Rut ung tuyen") hoac INQUIRING ("Khong quan tam
     * nua") - dung chung 1 gia tri enum WITHDRAWN, chi khac SYSTEM message theo nguon goc (dac
     * ta muc 5 bang o cuoi). Dong kenh chat neu da co (dac ta muc 6). Cung cho phep rut tu
     * TIME_CHANGED_NEEDS_RECONFIRM (UC07 Tier 3) - Tasker khong dong y gio moi Poster vua doi
     * thi rut, dung chung SYSTEM message voi truong hop rut tu PENDING (ve ban chat van la
     * "khong nhan viec nay nua").
     */
    @Transactional
    public TaskApplicationResponse withdraw(UUID taskerId, UUID taskId, UUID applicationId) {
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        TaskApplication application = applicationRepository
                .findByIdAndTaskIdAndTaskerId(applicationId, taskId, taskerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        TaskApplicationStatus previousStatus = application.getStatus();
        if (previousStatus != TaskApplicationStatus.PENDING && previousStatus != TaskApplicationStatus.INQUIRING
                && previousStatus != TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_WITHDRAWABLE);
        }
        Instant now = clock.instant();
        application.withdraw(now);
        // refTaskEditEventId chi khac null khi rut tu TIME_CHANGED_NEEDS_RECONFIRM - cho FE hien
        // ly do goi y "giờ mới không phù hợp" tren banner thong bao (yeu cau nguoi dung
        // 2026-10-06), khong bia them 1 tinh nang ly do tu do nhap.
        // Chi gan khi con ly do GIO cho xac nhan: don cho vi tu choi gia thi "gio moi khong phu hop" khong dung.
        UUID refTaskEditEventId = previousStatus == TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM
                && reconfirmReasonResolver.resolve(application).timeChangePending()
                ? latestScheduledAtEditEventId(taskId) : null;
        applicationEventRepository.save(
                TaskApplicationEvent.withdrawn(UUID.randomUUID(), application.getId(), refTaskEditEventId, now));
        String taskerName = resolveDisplayName(taskerId);
        String systemMessage = previousStatus == TaskApplicationStatus.INQUIRING
                ? ChatSystemMessages.taskerStoppedInquiring(taskerName)
                : ChatSystemMessages.taskerWithdrewApplication(taskerName);
        chatFacade.closeChannelIfExists(applicationId, systemMessage);
        // Bao Poster biet Tasker vua rut ung tuyen (UC17, xem ADR-005).
        eventPublisher.publishEvent(
                new TaskApplicationWithdrawnEvent(application.getId(), taskId, task.getPosterId(), taskerId));
        return toApplicationResponse(application);
    }

    /**
     * Id lan Poster doi SCHEDULED_AT gan nhat cua task nay, neu co - dung de gan
     * refTaskEditEventId cho TaskApplicationEvent WITHDRAWN/TIME_RECONFIRMED (xem Javadoc
     * withdraw()/reconfirmAfterTimeChange()).
     */
    private UUID latestScheduledAtEditEventId(UUID taskId) {
        List<TaskEditEvent> latest = editEventRepository
                .findWithScheduledAtChangeOrderByCreatedAtDesc(taskId, PageRequest.of(0, 1));
        return latest.isEmpty() ? null : latest.get(0).getId();
    }

    /**
     * Gio lam viec TRUOC lan doi SCHEDULED_AT gan nhat cua task nay, va thoi diem Poster doi gio
     * do - dung cho MyApplicationResponse.previousScheduledAt/timeChangedAt (yeu cau nguoi dung
     * 2026-10-12, man Tasker xac nhan lai gio moi; occurredAt them 2026-10-13 de FE sap xep thu
     * tu cac banner thong bao tren the "Viec cua toi" theo thoi gian xay ra THAT, khi 1 don vua
     * co doi gio vua co de xuat gia dang cho cung luc - xem ApplicationRow ben FE). previousScheduledAt
     * cung nguon du lieu (TaskEditChange.oldValue, chuoi Instant ISO-8601) voi
     * TaskService.resolveTimeChangeSummary() ben phia Poster; occurredAt la createdAt cua chinh
     * TaskEditEvent do. Ca 2 field null neu task chua tung doi SCHEDULED_AT.
     */
    private record TimeChangeSnapshot(Instant previousScheduledAt, Instant occurredAt) {
        static final TimeChangeSnapshot EMPTY = new TimeChangeSnapshot(null, null);
    }

    private TimeChangeSnapshot resolveTimeChangeSnapshot(UUID taskId) {
        List<TaskEditEvent> latest = editEventRepository
                .findWithScheduledAtChangeOrderByCreatedAtDesc(taskId, PageRequest.of(0, 1));
        if (latest.isEmpty()) {
            return TimeChangeSnapshot.EMPTY;
        }
        TaskEditEvent event = latest.get(0);
        Instant previousScheduledAt = editChangeRepository.findByEventIdOrderBySortOrderAsc(event.getId()).stream()
                .filter(change -> change.getField() == TaskEditableField.SCHEDULED_AT)
                .findFirst()
                .map(TaskEditChange::getOldValue)
                .map(Instant::parse)
                .orElse(null);
        return new TimeChangeSnapshot(previousScheduledAt, event.getCreatedAt());
    }

    /**
     * Tasker bam "Van nhan viec" sau khi Poster doi "Thoi gian mong muon" (UC07 Tier 3) - don
     * tro ve PENDING, Poster lai chon duoc nguoi nay o UC11 nhu binh thuong. Chan: don khong
     * thuoc ve taskerId nay hoac khong ton tai (APPLICATION_NOT_FOUND), don khong con dang
     * TIME_CHANGED_NEEDS_RECONFIRM (APPLICATION_NOT_PENDING - tai su dung ma loi nay, y nghia
     * chung la "don khong con o trang thai cho phep hanh dong nay"), task khong con OPEN (vd da
     * bi Poster huy hoac giao cho Tasker khac trong luc dang cho xac nhan - TASK_NOT_OPEN).
     */
    @Transactional
    public TaskApplicationResponse reconfirmAfterTimeChange(UUID taskerId, UUID taskId, UUID applicationId) {
        TaskApplication application = applicationRepository
                .findByIdAndTaskIdAndTaskerId(applicationId, taskId, taskerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (application.getStatus() != TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_PENDING);
        }
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_NOT_OPEN);
        }
        Instant now = clock.instant();
        application.reconfirmAfterTimeChange(now);
        applicationEventRepository.save(TaskApplicationEvent.timeReconfirmed(UUID.randomUUID(), application.getId(),
                latestScheduledAtEditEventId(taskId), now));
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.taskerReconfirmedAfterTimeChange(resolveDisplayName(taskerId)));
        // Bao Poster (nguoi da doi gio ban dau) biet Tasker van giu lich (UC17) - doi xung voi
        // TaskTimeChangedEvent o updateTask().
        eventPublisher.publishEvent(
                new TaskTimeReconfirmedEvent(applicationId, taskId, task.getPosterId(), taskerId));
        return toApplicationResponse(application);
    }

    /**
     * Tasker bam "Ung tuyen" tu 1 don dang INQUIRING (the "Dang hoi them") de chuyen thang
     * thanh PENDING - MO RONG ngoai dac ta muc 3 (ban dau chi nang cap qua acceptPriceProposal
     * khi Dong y de xuat gia trong chat), theo yeu cau nguoi dung 2026-09-21: Tasker duoc chu
     * dong ung tuyen thang tu don hoi them, khong bat buoc phai thuong luong gia truoc (xem
     * PROGRESS-TASK-TASKER-MODULE.md). Chan: don khong thuoc ve taskerId nay hoac khong ton tai
     * (APPLICATION_NOT_FOUND), don khong con INQUIRING (APPLICATION_NOT_INQUIRING), task khong
     * con OPEN - vd da bi giao cho Tasker khac trong luc dang hoi them (TASK_NOT_OPEN). Dung
     * lai upgradeToPendingFromInquiring() da co san tren entity (cung method acceptPriceProposal
     * dang dung), gui SYSTEM message vao kenh chat da mo cua don nay, KHONG dong kenh. Tu day don
     * da thanh PENDING that su (giong het apply()) nen cung publish TaskApplicationCreatedEvent
     * de bao Poster "co ung vien moi" (UC17/ADR-005) - sua 2026-10-16, truoc do luong nay chi gui
     * SYSTEM message trong chat nen Poster khong nhan duoc notification nhu luong ung tuyen thang.
     *
     * <p>Addendum (2026-11-01, quyet dinh nguoi dung) - cung gate tai khoan ngan hang VERIFIED voi
     * apply(): hoi them (createInquiry) van KHONG bi chan, nhung buoc chuyen INQUIRING -> PENDING la
     * luc thuc su ung tuyen nen phai chan o day, neu khong Tasker chua lien ket ngan hang co the di
     * vong qua gate cua apply() bang cach hoi them truoc roi ung tuyen tu don hoi them.
     */
    @Transactional
    public TaskApplicationResponse applyFromInquiry(UUID taskerId, UUID taskId, UUID applicationId) {
        if (!paymentFacade.hasVerifiedBankAccount(taskerId)) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED_FOR_APPLY);
        }
        TaskApplication application = applicationRepository
                .findByIdAndTaskIdAndTaskerId(applicationId, taskId, taskerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (application.getStatus() != TaskApplicationStatus.INQUIRING) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_INQUIRING);
        }
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_NOT_OPEN);
        }
        // Viec da qua gio hen thi khong chuyen tu "hoi them" sang ung tuyen chinh thuc (2026-11-13).
        scheduleGuard.requireNotOverdue(task.getScheduledAt(), clock.instant());
        application.upgradeToPendingFromInquiring();
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.taskerAppliedFromInquiry(resolveDisplayName(taskerId)));
        eventPublisher.publishEvent(new TaskApplicationCreatedEvent(application.getId(), taskId,
                task.getPosterId(), taskerId));
        return toApplicationResponse(application);
    }

    /**
     * Poster moi truc tiep 1 Tasker nhan cong viec (UC09, Round B5, sua lai 2026-09-17 theo
     * TaskConnect_Chat_ImplementationSpec.md muc 8/8.1 ban cap nhat) - chong spam bang 4 gate:
     * Tasker phai dang bat accepts_direct_invites cho dung category cua task
     * (DIRECT_INVITES_DISABLED); khong dang bi chan boi requireNoBlockingApplication (dang co
     * don ACTIVE, hoac tung DECLINED/REJECTED cho task nay); so loi moi INVITED dang cho cua
     * task chua vuot nguong (INVITE_LIMIT_REACHED, doc tu AdminFacade). Moi lai sau khi don cu
     * da WITHDRAWN/REJECTED_AUTO/INVITE_EXPIRED tao MOT DONG MOI HOAN TOAN (application_id moi,
     * kenh chat moi) - khac han thiet ke Round B5 ban dau (tai su dung dong/kenh cu qua
     * reinvite()/reopen(), da bi go bo, xem docs/PROGRESS-CHAT-MODULE.md). Gia de nghi kem theo
     * (neu co) di qua kenh chat nhu 1 PRICE_PROPOSAL, khong luu thang vao proposedPrice (xem
     * Javadoc TaskApplication.invite()).
     */
    @Transactional
    public TaskApplicationResponse invite(UUID posterId, UUID taskId, InviteTaskerRequest request) {
        Task task = requireOwnedTask(posterId, taskId);
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_NOT_OPEN);
        }
        // Viec da qua gio hen thi khong moi them Tasker (2026-11-13).
        scheduleGuard.requireNotOverdue(task.getScheduledAt(), clock.instant());
        UUID taskerId = request.taskerId();
        if (taskerId.equals(posterId)) {
            throw new BusinessException(ErrorCode.CANNOT_APPLY_OWN_TASK);
        }
        if (!userFacade.acceptsDirectInvites(taskerId, task.getCategoryId())) {
            throw new BusinessException(ErrorCode.DIRECT_INVITES_DISABLED);
        }
        requireNoBlockingApplication(taskId, taskerId);
        if (applicationRepository.countByTaskIdAndStatus(taskId, TaskApplicationStatus.INVITED)
                >= adminFacade.getMaxConcurrentInvitesPerTask()) {
            throw new BusinessException(ErrorCode.INVITE_LIMIT_REACHED);
        }

        Instant now = clock.instant();
        Instant expiresAt = now.plus(Duration.ofHours(adminFacade.getInviteExpiryHours()));
        TaskApplication application = TaskApplication.invite(UUID.randomUUID(), taskId, taskerId, request.message(),
                now, expiresAt);
        applicationRepository.save(application);

        String posterName = resolveDisplayName(posterId);
        chatFacade.openChannelForInvite(application.getId(), posterId, ChatSystemMessages.posterInvited(posterName),
                request.proposedPrice(), request.message(), now);
        // Bao Tasker biet minh vua duoc moi (UC17, xem ADR-005). Truoc 2026-11-16 luong nay chi
        // gui 1 email (TaskerInviteCreatedListener cua module Matching, da xoa) - khong co dong
        // notification_items nao nen loi moi khong he xuat hien o chuong thong bao.
        eventPublisher.publishEvent(
                new TaskInviteCreatedEvent(application.getId(), taskId, posterId, taskerId));
        return toApplicationResponse(application);
    }

    /**
     * Tasker nhan mot loi moi truc tiep dang INVITED - chuyen PENDING, xoa han het han. Phong
     * ho truong hop vua het han ma tien trinh nen (InviteExpirySweeperJob) chua kip quet toi
     * (dac ta muc 8): neu da qua expires_at, tu chuyen INVITE_EXPIRED ngay va bao loi thay vi
     * cho nhan thanh cong mot loi moi thuc ra da het han.
     *
     * <p>Addendum 2026-11-16 (hop nhat luong moi ve module Task) - them 4 gate ve tu cach nhan
     * viec, DUNG 4 gate voi apply(): tai khoan ngan hang VERIFIED, khong no phi nen tang qua
     * han, khong no hoan tien khieu nai qua han, khong dang bi che tai. Truoc dot nay chi
     * TaskerInviteService.accept() (module Matching, da xoa) co cac gate nay - neu khong mang
     * sang day thi hop nhat se MO LAI dung cac lo hong do: Tasker dang no/bi che tai nhan loi
     * moi, viec hoan tat, he thong khong tu dong chi tra duoc vi khong co tai khoan nhan tien.
     */
    @Transactional
    public TaskApplicationResponse acceptInvite(UUID taskerId, UUID taskId, UUID applicationId) {
        if (!paymentFacade.hasVerifiedBankAccount(taskerId)) {
            throw new BusinessException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED_FOR_INVITE);
        }
        if (paymentFacade.hasOverdueFeeObligation(taskerId)) {
            throw new BusinessException(ErrorCode.PLATFORM_FEE_OVERDUE);
        }
        if (paymentFacade.hasOverdueRefundObligation(taskerId)) {
            throw new BusinessException(ErrorCode.REFUND_OBLIGATION_OVERDUE);
        }
        if (userFacade.isSanctioned(taskerId)) {
            throw new BusinessException(ErrorCode.TASKER_SANCTIONED_FOR_INVITE);
        }
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        TaskApplication application = applicationRepository
                .findByIdAndTaskIdAndTaskerId(applicationId, taskId, taskerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        requireInviteStillValid(application);
        application.acceptInvite(clock.instant());
        // Bao Poster biet loi moi cua ho da duoc nhan - buoc tiep theo la Poster bam "Chon nguoi
        // nay" + chon phuong thuc thanh toan (UC11), viec CHUA duoc giao o day.
        eventPublisher.publishEvent(
                new TaskInviteAcceptedEvent(applicationId, taskId, task.getPosterId(), taskerId));
        return toApplicationResponse(application);
    }

    /** Tasker tu choi mot loi moi truc tiep dang INVITED - chan moi lai vinh vien (TASKER_DECLINED_PERMANENTLY), dong kenh chat. */
    @Transactional
    public TaskApplicationResponse declineInvite(UUID taskerId, UUID taskId, UUID applicationId) {
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        TaskApplication application = applicationRepository
                .findByIdAndTaskIdAndTaskerId(applicationId, taskId, taskerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        requireInviteStillValid(application);
        application.declineInvite(clock.instant());
        chatFacade.closeChannelIfExists(applicationId,
                ChatSystemMessages.taskerDeclinedInvite(resolveDisplayName(taskerId)));
        // Bao Poster biet loi moi bi tu choi (UC17) - truoc 2026-11-16 luong nay im lang hoan toan.
        eventPublisher.publishEvent(
                new TaskInviteDeclinedEvent(applicationId, taskId, task.getPosterId(), taskerId));
        return toApplicationResponse(application);
    }

    /**
     * Poster tu thu hoi mot loi moi Tasker chua phan hoi (tinh nang moi 2026-11-16, quyet dinh
     * nguoi dung khi hop nhat luong moi) - chi tu INVITED (APPLICATION_NOT_PENDING neu khac),
     * chuyen INVITE_REVOKED + dong kenh chat. KHONG chan moi lai sau nay (khac declineInvite):
     * chinh Poster la nguoi rut lai y dinh, khong co ly do gi de chan ho moi lai nguoi do.
     *
     * <p>KHONG kiem tra expires_at nhu requireInviteStillValid(): mot loi moi vua qua han ma
     * tien trinh nen chua kip quet van nen thu hoi duoc (ket cuc nguoi dung mong doi - loi moi
     * ket thuc - la giong nhau), chan lai chi lam Poster bi ket o mot dong khong bam duoc gi.
     */
    @Transactional
    public TaskApplicationResponse revokeInvite(UUID posterId, UUID taskId, UUID applicationId) {
        requireOwnedTask(posterId, taskId);
        TaskApplication application = applicationRepository.findByIdAndTaskId(applicationId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (application.getStatus() != TaskApplicationStatus.INVITED) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_PENDING);
        }
        application.revokeInvite(clock.instant());
        chatFacade.closeChannelIfExists(applicationId,
                ChatSystemMessages.posterRevokedInvite(resolveDisplayName(posterId)));
        // Bao Tasker biet loi moi da nhan truoc do khong con hieu luc (UC17).
        eventPublisher.publishEvent(
                new TaskInviteRevokedEvent(applicationId, taskId, posterId, application.getTaskerId()));
        return toApplicationResponse(application);
    }

    /**
     * Gate chung cho acceptInvite/declineInvite: don phai dang INVITED (APPLICATION_NOT_PENDING
     * neu khac) va chua qua han. Neu da qua han ma tien trinh nen (InviteExpirySweeperJob) chua
     * kip quet toi, CHI bao loi INVITE_EXPIRED - KHONG tu sua trang thai/dong kenh ngay tai day:
     * lam vay se bi ROLLBACK ngay lap tuc cung voi BusinessException nem ra sau do (ca hai nam
     * chung 1 @Transactional cua acceptInvite/declineInvite, khong phai loi nghiep vu ma la loi
     * da phat hien khi smoke test round B5 - xem docs/PROGRESS-CHAT-MODULE.md). Viec tu sua
     * trang thai that su thuoc ve sweepExpiredInvites() (chay dinh ky, transaction rieng).
     */
    private void requireInviteStillValid(TaskApplication application) {
        if (application.getStatus() != TaskApplicationStatus.INVITED) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_PENDING);
        }
        if (application.getExpiresAt() != null && !application.getExpiresAt().isAfter(clock.instant())) {
            throw new BusinessException(ErrorCode.INVITE_EXPIRED);
        }
    }

    /**
     * Quet toan bo loi moi INVITED da qua expires_at, chuyen INVITE_EXPIRED + dong kenh chat
     * neu co (dac ta muc 8) - KHONG chan moi lai (khac DECLINED, xem invite()). Chay dinh ky
     * boi InviteExpirySweeperJob (task/infrastructure).
     */
    @Transactional
    public void sweepExpiredInvites() {
        Instant now = clock.instant();
        for (TaskApplication application : applicationRepository
                .findByStatusAndExpiresAtBefore(TaskApplicationStatus.INVITED, now)) {
            application.expireInvite(now);
            chatFacade.closeChannelIfExists(application.getId(), ChatSystemMessages.INVITE_EXPIRED);
            // Bao Poster biet loi moi da het han (UC17, them 2026-11-16) - cung ly do voi
            // EscrowPaymentExpiredEvent: khong ai bam gi ca nen neu khong bao thi Poster cu
            // tuong con nguoi dang can nhac. Doc Task tung dong: vong lap nay thuc te rat ngan
            // (chi cac loi moi VUA qua han trong 5 phut gan nhat), khong can gom truy van.
            taskRepository.findById(application.getTaskId()).ifPresent(task -> eventPublisher.publishEvent(
                    new TaskInviteExpiredEvent(application.getId(), task.getId(), task.getPosterId(),
                            application.getTaskerId())));
        }
    }

    /**
     * Trang thai duoc coi la dang "chan" viec tao 1 don moi (ung tuyen/hoi them/moi) cho cung 1
     * cap task+tasker - dac ta muc 8 ban cap nhat 2026-09-17: ACTIVE (chua ket thuc, chi co the
     * co toi da 1 dong o nhom nay tai 1 thoi diem) hoac da tung bi tu choi dich danh (DECLINED -
     * Tasker tu choi loi moi; REJECTED - Poster tu choi thu cong, quyet dinh nguoi dung
     * 2026-09-17 coi tuong duong DECLINED). Cac trang thai da ket thuc KHAC (WITHDRAWN,
     * REJECTED_AUTO, INVITE_EXPIRED) khong nam trong danh sach nay - khong chan gi ca.
     * TIME_CHANGED_NEEDS_RECONFIRM them cho UC07 (Poster doi thoi gian mong muon) - don dang cho
     * Tasker xac nhan lai van la 1 dong ACTIVE, khong the co dong thu 2 song song.
     */
    private static final Set<TaskApplicationStatus> BLOCKING_APPLICATION_STATUSES = EnumSet.of(
            TaskApplicationStatus.PENDING, TaskApplicationStatus.INQUIRING, TaskApplicationStatus.INVITED,
            TaskApplicationStatus.DECLINED, TaskApplicationStatus.REJECTED,
            TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);

    /**
     * Dieu kien chung truoc khi tao 1 don ung tuyen moi (du la apply() hay createInquiry()):
     * task phai ton tai va dang OPEN, khong duoc tu ung tuyen/hoi viec cua chinh minh, va khong
     * dang bi chan boi requireNoBlockingApplication.
     */
    private Task requireOpenTaskForNewApplication(UUID taskerId, UUID taskId) {
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_NOT_OPEN);
        }
        if (task.getPosterId().equals(taskerId)) {
            throw new BusinessException(ErrorCode.CANNOT_APPLY_OWN_TASK);
        }
        // Viec qua gio hen khong nhan them ung tuyen/hoi viec (2026-11-13).
        scheduleGuard.requireNotOverdue(task.getScheduledAt(), clock.instant());
        requireNoBlockingApplication(taskId, taskerId);
        return task;
    }

    /**
     * Chan tao 1 don moi (ung tuyen/hoi them/moi) cho cap task+tasker nay neu dang co don ACTIVE
     * (PENDING/INQUIRING/INVITED - bao loi ALREADY_APPLIED) hoac tung bi DECLINED/REJECTED (bao
     * loi TASKER_DECLINED_PERMANENTLY - chan vinh vien). Khong con dua vao UNIQUE constraint o
     * DB (da bo, xem V33__drop_unique_task_applications_task_tasker.sql) - kiem tra hoan toan o
     * tang service theo quyet dinh nguoi dung 2026-09-17 (chap nhan rui ro race condition rat
     * nho giua 2 request gan nhu dong thoi, phu hop quy mo do an).
     */
    private void requireNoBlockingApplication(UUID taskId, UUID taskerId) {
        List<TaskApplication> blocking = applicationRepository.findByTaskIdAndTaskerIdAndStatusIn(taskId, taskerId,
                BLOCKING_APPLICATION_STATUSES);
        for (TaskApplication existing : blocking) {
            if (existing.getStatus() == TaskApplicationStatus.DECLINED
                    || existing.getStatus() == TaskApplicationStatus.REJECTED) {
                throw new BusinessException(ErrorCode.TASKER_DECLINED_PERMANENTLY);
            }
        }
        if (!blocking.isEmpty()) {
            throw new BusinessException(ErrorCode.ALREADY_APPLIED);
        }
    }

    /** Toan bo don ung tuyen (moi trang thai) cua chinh Tasker dang goi - dung cho man "Viec da nhan". */
    @Transactional(readOnly = true)
    public List<MyApplicationResponse> listMyApplications(UUID taskerId) {
        List<TaskApplication> applications = applicationRepository.findByTaskerIdAndExternalInviteRefIsNullOrderByCreatedAtDesc(taskerId);
        if (applications.isEmpty()) {
            return List.of();
        }
        List<UUID> taskIds = applications.stream().map(TaskApplication::getTaskId).distinct().toList();
        Map<UUID, Task> taskById = taskRepository.findAllById(taskIds).stream()
                .collect(Collectors.toMap(Task::getId, t -> t));
        Map<UUID, String> categoryNameById = activeCategoryNameById();
        Map<UUID, List<String>> imageUrlsByTaskId = imageUrlsByTaskId(taskIds);
        Map<UUID, String> posterNameById = new HashMap<>();
        // Doc toa do ho so 1 lan cho ca danh sach (khong phai moi task) - rong neu Tasker
        // chua khai bao toa do, luc do distanceKm tra ve null cho moi dong (xem Javadoc
        // MyApplicationResponse.distanceKm).
        Optional<TaskerLocationSummary> ownLocation = userFacade.findOwnLocation(taskerId);
        // De xuat doi lich dang cho (2026-10-27) - 1 lan cho ca danh sach, chi don cua task ASSIGNED
        // (chi luc do moi doi lich duoc, xem Javadoc MyApplicationResponse.pendingRescheduleProposedTime).
        Map<UUID, PendingRescheduleProposal> pendingRescheduleByApplicationId = chatFacade.findPendingRescheduleProposals(
                applications.stream()
                        .filter(app -> taskById.containsKey(app.getTaskId())
                                && taskById.get(app.getTaskId()).getStatus() == TaskStatus.ASSIGNED)
                        .map(TaskApplication::getId)
                        .collect(Collectors.toSet()));
        return applications.stream()
                .filter(app -> taskById.containsKey(app.getTaskId()))
                .map(app -> {
                    Task task = taskById.get(app.getTaskId());
                    String posterName = posterNameById.computeIfAbsent(task.getPosterId(), this::resolveDisplayName);
                    PriceSnapshot price = priceSnapshotFor(app.getId(), app.getTaskerId());
                    Optional<BookingSummary> booking = bookingFacade.findByApplicationId(app.getId());
                    // Chi can truy van TaskEditChange khi Tasker THAT SU dang can xac nhan lai -
                    // tranh query thua cho moi don khac (phan lon khong o trang thai nay).
                    ApplicationReconfirmReasonResolver.Reasons reasons = app.getStatus()
                            == TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM
                            ? reconfirmReasonResolver.resolve(app)
                            : new ApplicationReconfirmReasonResolver.Reasons(false, false);
                    TimeChangeSnapshot timeChange = reasons.timeChangePending()
                            ? resolveTimeChangeSnapshot(task.getId())
                            : TimeChangeSnapshot.EMPTY;
                    Double distanceKm = ownLocation
                            .map(loc -> GeoUtils.distanceKm(loc.lat(), loc.lng(), task.getLat(), task.getLng()))
                            .orElse(null);
                    PendingRescheduleProposal reschedule = booking.isPresent()
                            ? pendingRescheduleByApplicationId.get(app.getId()) : null;
                    Instant rescheduleFromPoster = reschedule != null && !taskerId.equals(reschedule.proposerAccountId())
                            ? reschedule.proposedTime() : null;
                    return new MyApplicationResponse(app.getId(), app.getStatus(), app.getInitiatedBy(),
                            app.getExpiresAt(), app.getProposedArrivalText(),
                            app.getMessage(), app.getCreatedAt(), app.getRespondedAt(), task.getId(), task.getTitle(),
                            task.getDescription(), task.getAddressText(), task.getLocationType(),
                            task.getArrivalNotes(), task.getSuppliesStatus(), task.getSuppliesNote(),
                            task.getLat(), task.getLng(), task.getBudgetAmount(), task.getScheduledAt(),
                            task.getStatus(), task.getCategoryId(),
                            categoryNameById.get(task.getCategoryId()), posterName, task.getPosterId(),
                            imageUrlsByTaskId.getOrDefault(task.getId(), List.of()), price.agreedAmount(),
                            isActiveBooking(booking), booking.map(BookingSummary::status).orElse(null),
                            timeChange.previousScheduledAt(), price.pendingAmount(), price.pendingProposalProposedBy(),
                            timeChange.occurredAt(), price.pendingAt(),
                            task.getCancelReason(), distanceKm, rescheduleFromPoster,
                            booking.map(BookingSummary::heldAt).orElse(null),
                            booking.map(BookingSummary::releasedAt).orElse(null),
                            reasons.timeChangePending(), reasons.priceRejectionPending(), task.isUrgent(),
                            booking.map(BookingSummary::completedAt).orElse(null),
                            booking.map(BookingSummary::paymentMethod).orElse(null),
                            booking.map(BookingSummary::reworkDueAt).orElse(null),
                            booking.map(BookingSummary::reworkSubmittedAt).orElse(null),
                            booking.map(BookingSummary::reworkReviewDueAt).orElse(null),
                            booking.map(BookingSummary::reworkCount).orElse(0),
                            booking.map(BookingSummary::cancellationReason).orElse(null));
                })
                .toList();
    }

    /**
     * So thu nhap cua chinh Tasker dang goi (Checkpoint 11, man ThuNhapPage.tsx) - ghep
     * WithdrawRequestSummary tho tu PaymentFacade.listWithdrawals() (chi co bookingId, khong co
     * ten viec vi Payment khong duoc goi nguoc len Booking/Task) voi ten viec doc qua
     * BookingFacade.findById() + chinh taskRepository cua module nay. Mot khoan khong suy ra duoc
     * bookingId/booking/task (khong nen xay ra trong luong hien tai) van tra ve, chi voi
     * taskId/taskTitle = null - khong loai bo khoi so de Tasker khong bi "mat" 1 dong tien.
     */
    @Transactional(readOnly = true)
    public List<EarningLedgerEntryResponse> listMyEarnings(UUID taskerId) {
        List<WithdrawRequestSummary> withdrawals = paymentFacade.listWithdrawals(taskerId);
        if (withdrawals.isEmpty()) {
            return List.of();
        }
        // Buoc 1: tu bookingId suy ra taskId qua BookingFacade (Task -> Booking, da cho phep san).
        Map<UUID, UUID> taskIdByBookingId = new HashMap<>();
        for (WithdrawRequestSummary w : withdrawals) {
            if (w.bookingId() == null || taskIdByBookingId.containsKey(w.bookingId())) continue;
            bookingFacade.findById(w.bookingId()).ifPresent(b -> taskIdByBookingId.put(w.bookingId(), b.taskId()));
        }
        // Buoc 2: 1 truy van duy nhat lay ten tat ca task lien quan (tranh N+1 query).
        List<UUID> taskIds = taskIdByBookingId.values().stream().distinct().toList();
        Map<UUID, String> titleByTaskId = taskRepository.findAllById(taskIds).stream()
                .collect(Collectors.toMap(Task::getId, Task::getTitle));
        return withdrawals.stream()
                .map(w -> {
                    UUID taskId = w.bookingId() != null ? taskIdByBookingId.get(w.bookingId()) : null;
                    return new EarningLedgerEntryResponse(w.id(), w.bookingId(), taskId,
                            taskId != null ? titleByTaskId.get(taskId) : null, w.bankAccountId(), w.amount(),
                            w.status(), w.failureReason(), w.retryCount(), w.nextRetryAt(), w.createdAt(),
                            w.completedAt());
                })
                .toList();
    }

    /**
     * Danh sach nghia vu nop phi nen tang CHUA tra cua chinh Tasker dang goi (luong "tra tien
     * mat", quyet dinh nguoi dung 2026-10-15) - dung cho banner nhac no o FE
     * (TaskerOverview/TaskerJobsPage), cung ky thuat ghep bookingId -> taskId voi
     * listMyEarnings() o tren (PaymentFacade chi tra bookingId tho, khong duoc goi nguoc len
     * Booking/Task). Rong neu Tasker khong co khoan nao con PENDING/OVERDUE.
     */
    @Transactional(readOnly = true)
    public List<MyPlatformFeeObligationResponse> listMyPlatformFeeObligations(UUID taskerId) {
        List<PlatformFeeObligationSummary> obligations = paymentFacade.findUnpaidFeeObligations(taskerId);
        if (obligations.isEmpty()) {
            return List.of();
        }
        Map<UUID, UUID> taskIdByBookingId = new HashMap<>();
        for (PlatformFeeObligationSummary o : obligations) {
            bookingFacade.findById(o.bookingId()).ifPresent(b -> taskIdByBookingId.put(o.bookingId(), b.taskId()));
        }
        List<UUID> taskIds = taskIdByBookingId.values().stream().distinct().toList();
        Map<UUID, String> titleByTaskId = taskRepository.findAllById(taskIds).stream()
                .collect(Collectors.toMap(Task::getId, Task::getTitle));
        return obligations.stream()
                .map(o -> {
                    UUID taskId = taskIdByBookingId.get(o.bookingId());
                    return new MyPlatformFeeObligationResponse(o.bookingId(), taskId,
                            taskId != null ? titleByTaskId.get(taskId) : null, o.amount(), o.status(), o.dueAt());
                })
                .toList();
    }

    /** Poster xem danh sach ung vien cua 1 cong viec cua chinh minh - 404 kieu TASK_NOT_FOUND neu khong phai chu. */
    @Transactional(readOnly = true)
    public List<TaskApplicationResponse> listApplicantsForOwner(UUID posterId, UUID taskId) {
        requireOwnedTask(posterId, taskId);
        return applicationRepository.findByTaskIdAndExternalInviteRefIsNull(taskId).stream().map(this::toApplicationResponse).toList();
    }

    /**
     * UC11 "Chon nguoi nay" - viet lai hoan toan tu Round B4 theo
     * TaskConnect_Chat_ImplementationSpec.md muc 7 (thay the accept()/markNeedsReconfirm()).
     * Gate: don phai dang PENDING, khong duoc co PRICE_PROPOSAL nao dang PROPOSED chua xu ly.
     * fee_base = gia da thuong luong (application.proposedPrice) neu co, else ngan sach goc
     * cua task (dac ta muc 4) - neu ca 2 deu null (task "thoa thuan" ma chua ai thuong luong
     * gia lan nao) thi khong the tao booking. Ung vien thang GIU NGUYEN PENDING (khong con goi
     * accept() - da chot voi nguoi dung khi lap ke hoach, dau hieu "da thang" la co booking
     * gan voi application). Moi don PENDING/INQUIRING/INVITED con lai cua task chuyen
     * REJECTED_AUTO (thay markNeedsReconfirm()) + dong kenh kem SYSTEM message chuan. Them
     * 2026-09-21: kenh cua chinh ung vien THANG cung nhan 1 SYSTEM message rieng
     * (taskerConfirmed(), lazy-create kenh neu chua tung chat gi) - truoc day chi cac ung vien
     * THUA moi co thong bao, ben thang khong biet gi ca cho toi khi tu load lai (xem
     * docs/PROGRESS-CHAT-MODULE.md). Kenh nay KHONG dong (con "Dang thuc hien"). Tu 2026-10-02
     * (quyet dinh nguoi dung) Poster bat buoc chon 1 PaymentMethod kem theo - BookingFacade dung
     * gia tri nay de tinh so tien phai giu that (gia lap) qua PaymentFacade, xem Javadoc
     * BookingFacade.createFromApplication().
     *
     * <p>Addendum (quyet dinh nguoi dung) - tich hop PayOS thuc: voi FULL_ESCROW method nay KHONG
     * con task.assignTo()/cascade REJECTED_AUTO/chat notify ngay nua - booking chi tao o
     * PENDING_ESCROW (Poster CHUA thanh toan), cac buoc do doi den khi webhook PayOS xac nhan
     * (xem {@link #finalizeAfterEscrowHeld}, goi tu PaymentEscrowEventConsumer). Task van OPEN,
     * cac ung vien khac van PENDING binh thuong trong luc cho - tranh "khoa nham" cong viec neu
     * Poster bo ngang khong thanh toan (quyet dinh nguoi dung, xem docs/PROGRESS-PAYMENT-MODULE.md).
     * Controller goi tiep {@code bookingFacade.requestEscrowCheckoutLink()} NGAY SAU method nay
     * (2 buoc rieng, khong chung transaction - xem Javadoc BookingFacade.requestEscrowCheckoutLink())
     * de lay checkoutUrl truoc khi tra response cho FE.
     *
     * <p>Addendum 2 (sua bug 2026-10-16) - FEE_ONLY_ESCROW (tra tien mat) KHONG di qua webhook
     * PayOS nao ca (booking tao THANG CONFIRMED, xem BookingFacadeImpl.createFromApplication()),
     * nen khong the doi finalizeAfterEscrowHeld() nhu FULL_ESCROW - truoc day day la nguyen nhan
     * Task.status ket OPEN vinh vien (Poster ket "Ghep viec") trong khi Booking.status da CONFIRMED
     * tuc thi (Tasker thay "Dang thuc hien" ngay). Tu ban sua nay, nhanh FEE_ONLY_ESCROW goi
     * finalizeAssignment() TRUC TIEP, dong bo, ngay trong transaction nay.
     */
    @Transactional
    public ConfirmApplicationResponse confirm(UUID posterId, UUID taskId, UUID applicationId,
            PaymentMethod paymentMethod) {
        Task task = requireOwnedTask(posterId, taskId);
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_ALREADY_ASSIGNED);
        }
        TaskApplication target = applicationRepository.findByIdAndTaskId(applicationId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (target.getStatus() != TaskApplicationStatus.PENDING) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_PENDING);
        }
        if (chatFacade.hasPendingProposal(applicationId, ChatMessageType.PRICE_PROPOSAL)) {
            throw new BusinessException(ErrorCode.PRICE_PROPOSAL_PENDING);
        }
        Long feeBase = target.getProposedPrice() != null ? target.getProposedPrice() : task.getBudgetAmount();
        if (feeBase == null) {
            throw new BusinessException(ErrorCode.MISSING_AGREED_PRICE);
        }
        // Yeu cau nguoi dung 2026-09-30: "Chon nguoi nay" bat buoc phai co thoi gian mong muon -
        // scheduledAt duoc dung lam initialScheduledAt cho Booking (dong tren) va la co so de
        // Tasker biet luc nao phai co mat, de trong den luc nay la khong hop ly.
        if (task.getScheduledAt() == null) {
            throw new BusinessException(ErrorCode.MISSING_SCHEDULED_AT);
        }
        // Quyet dinh nguoi dung 2026-11-13: chon Tasker (viec con OPEN) chi duoc khi gio hen con cach it nhat
        // task_min_lead_minutes - gio da qua/qua sat thi Poster phai doi gio truoc (Tasker xac nhan lai roi moi chon).
        scheduleGuard.requireLeadTime(task.getScheduledAt(), clock.instant());
        // Quyet dinh nguoi dung 2026-11-05: chan HANG o buoc nay (khong chan luc Tasker ung tuyen, o do
        // chi canh bao mem) - Tasker da duoc chon cho viec khac cach gio hen < cua so
        // "booking_conflict_window_minutes" thi Poster phai chon ung vien khac hoac doi gio.
        if (!bookingFacade.findScheduleConflicts(target.getTaskerId(), task.getScheduledAt(), taskId).isEmpty()) {
            throw new BusinessException(ErrorCode.TASKER_SCHEDULE_CONFLICT);
        }

        BookingSummary booking = bookingFacade.createFromApplication(applicationId, taskId, posterId,
                target.getTaskerId(), feeBase, paymentMethod, task.getScheduledAt());

        if (paymentMethod == PaymentMethod.FEE_ONLY_ESCROW) {
            // Luong "tra tien mat" (quyet dinh nguoi dung 2026-10-15): booking da tao THANG
            // CONFIRMED o BookingFacadeImpl.createFromApplication() (khong co holdInitial(), khong
            // co webhook "PaymentHeld" nao se den de kich hoat finalizeAfterEscrowHeld()). Phai tu
            // thuc hien NGAY phan orchestration (task.assignTo()/cascade/chat) o day, khong doi
            // webhook khong bao gio toi - neu khong Task.status ket OPEN vinh vien, Poster ket o
            // "Ghep viec" du Tasker da thay "Dang thuc hien" (Booking.status = CONFIRMED tuc thi).
            finalizeAssignment(booking, task, target, clock.instant());
        }

        long platformFee = computePlatformFee(feeBase);
        long payoutEstimate = feeBase - platformFee;
        // escrowHeldAmount doc lai qua BookingFacade thay vi tinh lai o day - tranh lap logic
        // tinh hold voi BookingFacadeImpl.computeHoldAmount() (nguon su that duy nhat cho cach
        // tinh theo tung PaymentMethod). heldAmount o day la MUC TIEU can giu (hold con PENDING,
        // chua thanh cong that), khong phai da giu duoc.
        long escrowHeldAmount = bookingFacade.getEscrowBreakdown(applicationId)
                .map(summary -> summary.heldAmount()).orElse(0L);
        return new ConfirmApplicationResponse(toApplicationResponse(target), booking.id(), feeBase,
                booking.paymentMethod(), escrowHeldAmount, platformFee, payoutEstimate, null);
    }

    /**
     * Xin lai (hoac tao moi neu lan truoc PayOS loi) link thanh toan cho escrow dang PENDING cua
     * application nay (Checkpoint 10, bu khoang trong "chua co endpoint xin lai link khi
     * checkoutUrl null" - ConfirmApplicationResponse.checkoutUrl chi tra 1 LAN duy nhat luc vua
     * confirm() xong, tai lai trang ThanhToanTamGiuPage.tsx sau do khong co cach nao lay lai).
     * Uy quyen hoan toan cho BookingFacade.requestEscrowCheckoutLink() (da idempotent - da co
     * checkoutUrl thi tra nguyen, khong tao link moi/khong goi PayOS them). KHONG @Transactional
     * o day (goi PayOS ben trong, cam giu transaction DB mo trong luc goi API ben ngoai - cung
     * quy tac voi confirm()/topUpExtraCost()). Nem TASK_NOT_FOUND neu posterId khong so huu task,
     * APPLICATION_NOT_FOUND neu applicationId khong thuoc task nay.
     */
    public BookingSummary requestEscrowCheckoutLink(UUID posterId, UUID taskId, UUID applicationId) {
        requireOwnedTask(posterId, taskId);
        applicationRepository.findByIdAndTaskId(applicationId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        return bookingFacade.requestEscrowCheckoutLink(applicationId);
    }

    /**
     * Tra nguoc bookingId -> taskId/applicationId (Checkpoint 10) - dung boi trang landing FE bat
     * PayOS dieu huong ve sau khi thanh toan/huy (returnUrl/cancelUrl, xem Javadoc
     * PaymentFacadeImpl) vi PayOS chi gui kem duoc bookingId, khong biet gi ve URL that cua
     * TaskConnect. Nem BOOKING_NOT_FOUND neu bookingId khong ton tai, FORBIDDEN neu accountId
     * khong lien quan gi den booking nay (tranh 1 nguoi dung do URL bookingId cua nguoi khac).
     *
     * <p>Addendum (sua bug 2026-10-16) - truoc day chi kiem tra posterId (dung cho 2 landing
     * page escrow/top-up, ca 2 deu do Poster thanh toan). Phi nen tang (platform-fee-return/
     * -cancel, xem PaymentFacadeImpl.requestPlatformFeeCheckoutLink()) lai do TASKER thanh toan -
     * method nay nhan chung {@code accountId} (co the la posterId HOAC taskerId cua booking) de
     * dung lai duoc cho ca 2 vai, tranh phai nhan doi logic tra nguoc bookingId.
     */
    @Transactional(readOnly = true)
    public BookingRedirectResponse resolveBookingRedirect(UUID accountId, UUID bookingId) {
        BookingSummary booking = bookingFacade.findById(bookingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!booking.posterId().equals(accountId) && !booking.taskerId().equals(accountId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return new BookingRedirectResponse(booking.taskId(), booking.applicationId());
    }

    /**
     * Webhook PayOS xac nhan da giu tien thanh cong cho 1 booking (moi) - goi tu
     * PaymentEscrowEventConsumer (module Task, dedupe qua task_processed_messages TRUOC khi goi
     * toi day). Chuyen Booking sang CONFIRMED qua BookingFacade.confirmEscrowHeld() roi thuc hien
     * DUNG phan orchestration truoc day nam trong confirm() (xem addendum Javadoc confirm()):
     * task.assignTo(), cascade REJECTED_AUTO cac don con lai, 2 thong bao chat. Dung CHUNG logic
     * cho ca luong ung tuyen thuong VA luong moi truc tiep - tu 2026-11-16 hai luong gap nhau
     * ngay o confirm(): Tasker nhan loi moi chi dua don ve PENDING, Poster van phai bam "Chon
     * nguoi nay" + chon phuong thuc thanh toan (UC11) nhu moi ung vien khac, nen o day khong con
     * phai phan biet nguon goc don nua (truoc do luong moi di duong rieng qua
     * TaskerInviteService.accept() cua module Matching, da xoa).
     */
    @Transactional
    public void finalizeAfterEscrowHeld(UUID bookingId) {
        BookingSummary booking = bookingFacade.confirmEscrowHeld(bookingId);
        Task task = taskRepository.findById(booking.taskId())
                .orElseThrow(() -> new IllegalStateException("Task " + booking.taskId() + " khong ton tai."));
        TaskApplication target = applicationRepository.findById(booking.applicationId())
                .orElseThrow(() -> new IllegalStateException(
                        "Application " + booking.applicationId() + " khong ton tai."));
        finalizeAssignment(booking, task, target, clock.instant());
    }

    /**
     * Phan orchestration dung chung khi 1 booking chinh thuc "chot" (du qua webhook PayOS cho
     * FULL_ESCROW hay ngay lap tuc cho FEE_ONLY_ESCROW/tra tien mat) - tach rieng tu than
     * finalizeAfterEscrowHeld() de confirm() co the goi truc tiep cho nhanh tra tien mat (xem
     * addendum Javadoc confirm()), khong duoc doi webhook "PaymentHeld" khong bao gio phat sinh.
     */
    private void finalizeAssignment(BookingSummary booking, Task task, TaskApplication target, Instant now) {
        task.assignTo(now);
        // Bao Tasker thang biet vua duoc chon (UC17, xem ADR-005).
        eventPublisher.publishEvent(
                new TaskAssignedEvent(booking.applicationId(), booking.taskId(), target.getTaskerId()));
        // Chi Tasker thang thay (xung "ban"); Poster vua bam "Chon nguoi nay" nen khong can dong nay.
        chatFacade.notifyApplicationConfirmed(booking.applicationId(),
                ChatSystemMessages.taskerConfirmed(resolveDisplayName(booking.posterId())), now, ChatAudience.TASKER);
        chatFacade.attachBooking(booking.applicationId(), booking.id());
        for (TaskApplication other : applicationRepository.findByTaskId(booking.taskId())) {
            if (!other.getId().equals(target.getId()) && isStillActiveForCascade(other.getStatus())) {
                other.rejectAuto(now);
                chatFacade.closeChannelIfExists(other.getId(), ChatSystemMessages.TASK_ASSIGNED_TO_ANOTHER);
                // Bao tung Tasker thua biet cong viec da duoc giao cho nguoi khac (UC17, xem ADR-005).
                eventPublisher.publishEvent(
                        new TaskApplicationRejectedAutoEvent(other.getId(), booking.taskId(), other.getTaskerId()));
            }
        }
    }

    /**
     * Escrow het han thanh toan cho 1 booking (moi) - goi tu PaymentEscrowEventConsumer, cung
     * nguon dedupe voi finalizeAfterEscrowHeld(). Chi can huy Booking qua
     * BookingFacade.cancelEscrowFailed() - Task van OPEN, TaskApplication van PENDING (chua ai
     * dong cham den trong confirm()), khong can don dep gi them.
     *
     * <p>Addendum 2026-11-14 (bao cao nguoi dung): phat them EscrowPaymentExpiredEvent de bao
     * POSTER. Truoc day luong nay hoan toan im lang - Poster dong tab thanh toan la khong con duong
     * nao biet lich hen da bi huy, tuong minh van dang co Tasker. CHI bao Poster, khong bao Tasker
     * (xem Javadoc EscrowPaymentExpiredEvent ve ly do).
     */
    @Transactional
    public void cancelAfterEscrowFailed(UUID bookingId) {
        BookingSummary cancelled = bookingFacade.cancelEscrowFailed(bookingId);
        eventPublisher.publishEvent(new EscrowPaymentExpiredEvent(cancelled.applicationId(), cancelled.taskId(),
                cancelled.posterId()));
    }

    /**
     * Cac trang thai con "song" bi cuon vao REJECTED_AUTO khi UC11 chon xong nguoi thang (dac ta
     * muc 5 so do). TIME_CHANGED_NEEDS_RECONFIRM them cho UC07 - don dang cho Tasker xac nhan
     * lai gio moi cung phai bi cuon, khong the "treo" mai sau khi task da ASSIGNED cho nguoi khac.
     */
    private boolean isStillActiveForCascade(TaskApplicationStatus status) {
        return status == TaskApplicationStatus.PENDING || status == TaskApplicationStatus.INQUIRING
                || status == TaskApplicationStatus.INVITED
                || status == TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM;
    }

    /**
     * Phi nen tang xem truoc = fee_base x ty le (doc tu AdminFacade, khong hardcode), lam tron
     * XUONG ve dong nguyen - phan du thuoc ve Tasker (.claude/rules/14-payment-escrow.md). Chi
     * la so lieu hien thi o dot nay (chua co Payment/escrow that giu tien).
     */
    private long computePlatformFee(long feeBase) {
        BigDecimal feeRate = adminFacade.getPlatformFeeRate();
        return BigDecimal.valueOf(feeBase).multiply(feeRate).setScale(0, RoundingMode.DOWN).longValueExact();
    }

    /**
     * Poster tu choi thu cong mot ung vien - chuyen don do sang REJECTED, khong dong den cac
     * don khac. Hanh dong nay GIU LAI ngoai dac ta Chat theo yeu cau nguoi dung (khac
     * REJECTED_AUTO - cascade tu dong cua he thong khi UC11 chon xong nguoi thang, Round B4) -
     * dong kenh chat neu da co, dung sat tinh than dac ta muc 6 (mo rong them REJECTED vao
     * danh sach trang thai dong kenh, xem docs/PROGRESS-CHAT-MODULE.md).
     */
    @Transactional
    public TaskApplicationResponse reject(UUID posterId, UUID taskId, UUID applicationId) {
        requireOwnedTask(posterId, taskId);
        TaskApplication target = applicationRepository.findByIdAndTaskId(applicationId, taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (target.getStatus() != TaskApplicationStatus.PENDING) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_PENDING);
        }
        target.reject(clock.instant());
        chatFacade.closeChannelIfExists(applicationId, ChatSystemMessages.posterRejectedManually(
                resolveDisplayName(posterId)));
        // Bao Tasker biet don cua minh vua bi tu choi thu cong (UC17, xem ADR-005).
        eventPublisher.publishEvent(
                new TaskApplicationRejectedEvent(applicationId, taskId, posterId, target.getTaskerId()));
        return toApplicationResponse(target);
    }

    /**
     * Tasker bam "Bat dau di chuyen" (2026-10-07) - uy quyen thang cho BookingFacade (da tu kiem
     * tra actingTaskerId dung la tasker cua booking nay), roi gui 1 SYSTEM message that cho
     * Poster qua Chat NGAY SAU, trong cung transaction - CHU Y khong goi 2 facade nay tu trong
     * BookingFacadeImpl (xem Javadoc class do ve ly do tranh circular bean dependency), phai goi
     * tiep o day, noi da san ca bookingFacade va chatFacade, giong dung cach confirm() dang lam
     * cho notifyApplicationConfirmed().
     */
    @Transactional
    public BookingSummary startBookingMoving(UUID applicationId, UUID actingTaskerId) {
        requireNoPendingReschedule(applicationId);
        BookingSummary summary = bookingFacade.startMoving(applicationId, actingTaskerId);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.taskerStartedMoving(resolveDisplayName(actingTaskerId)));
        return summary;
    }

    /** Tasker bam "Toi da den noi" (2026-10-07) - cung nguyen tac voi startBookingMoving(). */
    @Transactional
    public BookingSummary markBookingArrived(UUID applicationId, UUID actingTaskerId) {
        requireNoPendingReschedule(applicationId);
        BookingSummary summary = bookingFacade.markArrived(applicationId, actingTaskerId);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.taskerArrived(resolveDisplayName(actingTaskerId)));
        return summary;
    }

    /**
     * Chuyen booking ARRIVED -> WORKING (2026-10-07). Client tu goi ngay sau "Toi da den noi" vi khong con nut
     * "Bat dau lam" rieng, nen KHONG gui SYSTEM message: "da den noi" tren chat da mang nghia bat dau lam
     * (yeu cau nguoi dung 2026-10-31, tranh 2 dong lien tiep cho cung 1 lan bam).
     */
    @Transactional
    public BookingSummary startBookingWorking(UUID applicationId, UUID actingTaskerId) {
        requireNoPendingReschedule(applicationId);
        return bookingFacade.startWorking(applicationId, actingTaskerId);
    }

    /**
     * Chan cung (2026-11-16) cac buoc di chuyen/lam khi con 1 RESCHEDULE_PROPOSAL dang PROPOSED: gio hen
     * chua chot thi Tasker khong duoc xuat phat/bat dau. Muon tiep tuc phai Thu hoi hoac cho ben kia
     * Dong y/Tu choi. Dat o day (khong phai BookingFacadeImpl) vi Booking khong inject ChatFacade, xem
     * Javadoc BookingFacadeImpl.
     */
    private void requireNoPendingReschedule(UUID applicationId) {
        if (chatFacade.hasPendingProposal(applicationId, ChatMessageType.RESCHEDULE_PROPOSAL)) {
            throw new BusinessException(ErrorCode.RESCHEDULE_PENDING);
        }
    }

    /**
     * Tasker gui vi tri hien tai (2026-10-07) - uy quyen thang cho BookingFacade, KHONG gui them
     * SYSTEM message nao (vi tri gui lien tuc, se spam khung chat - Poster thay vi tri qua
     * WebSocket rieng, xem BookingLocationPublisher).
     */
    @Transactional
    public BookingSummary updateBookingTaskerLocation(UUID applicationId, UUID actingTaskerId, BigDecimal lat,
            BigDecimal lng) {
        return bookingFacade.updateTaskerLocation(applicationId, actingTaskerId, lat, lng);
    }

    /**
     * Tasker bam "Bao da xong" (2026-10-05, quyet dinh nguoi dung - vong doi hoan tat 2 buoc,
     * khong timeout) - uy quyen thang cho BookingFacade, da tu kiem tra actingTaskerId dung la
     * tasker cua booking nay (xem Javadoc BookingFacade.reportCompleted()). Khong can
     * requireOwnedTask o day - endpoint nay chi khoa theo applicationId, giong cac endpoint
     * "Chi phi phat sinh" da co. Tu 2026-10-07 gui them 1 SYSTEM message cho Poster qua Chat -
     * truoc dot nay buoc nay khong thong bao gi ca, day la lo hong duoc va, cung nguyen tac voi
     * startBookingMoving().
     */
    @Transactional
    public BookingSummary reportBookingDone(UUID applicationId, UUID actingTaskerId) {
        BookingSummary summary = bookingFacade.reportCompleted(applicationId, actingTaskerId);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.taskerReportedDone(resolveDisplayName(actingTaskerId)));
        return summary;
    }

    /**
     * Poster bam "Xac nhan hoan tat" (2026-10-05, quyet dinh nguoi dung) - uy quyen thang cho
     * BookingFacade, da tu kiem tra actingPosterId dung la poster cua booking nay VA dong bo
     * Task sang COMPLETED trong cung transaction (xem Javadoc BookingFacade.confirmCompletion()).
     * Tu 2026-10-07, BookingFacade cung da giai ngan THAT trong cung loi goi - gui them 1 SYSTEM
     * message cho Tasker bao so tien thuc su da vao vi (taskerNetAmount), cung nguyen tac voi
     * startBookingMoving() (goi tiep ChatFacade sau khi BookingFacade tra ve).
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW (luong "tra tien mat")
     * KHONG co taskerNetAmount nao de bao (BookingFacade.confirmCompletion() tra ve null cho
     * truong nay - KHONG duoc goi ChatSystemMessages.paymentReleased(long) truc tiep, se NPE luc
     * tu-unbox Long null). Doc lai nghia vu nop phi nen tang vua tao qua PaymentFacade (Task ->
     * Payment, da cho phep san) de bao dung so tien/han chot cho Tasker. Doc approvedExtraTotal
     * qua TaskExtraCostService TRUOC khi goi BookingFacade - batch chi phi phat sinh song o module
     * Task, Booking khong duoc doc nguoc (xem Javadoc BookingFacade.confirmCompletion()); so nay
     * chi thuc su duoc dung ben trong cho nhanh FEE_ONLY_ESCROW, FULL_ESCROW bo qua.
     */
    @Transactional
    public BookingSummary confirmBookingCompletion(UUID applicationId, UUID actingPosterId) {
        long confirmedExtraTotal = extraCostService.getConfirmedExtraTotal(applicationId);
        BookingSummary summary = bookingFacade.confirmCompletion(applicationId, actingPosterId, confirmedExtraTotal);
        if (summary.paymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            PlatformFeeObligationSummary obligation = bookingFacade.findByApplicationId(applicationId)
                    .flatMap(booking -> paymentFacade.findFeeObligation(booking.id()))
                    .orElseThrow(() -> new IllegalStateException(
                            "Application " + applicationId + " vua confirmCompletion() xong nhung khong tao duoc nghia vu phi nen tang."));
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.platformFeeObligationCreated(obligation.amount(), obligation.dueAt()),
                    ChatAudience.TASKER);
        } else {
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.paymentReleased(summary.taskerNetAmount()), ChatAudience.TASKER);
        }
        return summary;
    }

    /**
     * He thong tu dong xac nhan hoan tat thay Poster (V150, quyet dinh nguoi dung 2026-11-28,
     * dao nguoc "khong timeout" 2026-10-05) - goi tu BookingAutoConfirmJob, KHONG co actingPosterId
     * (khong ai dang nhap). Giong confirmBookingCompletion() o cac buoc giai ngan/nghia vu phi,
     * CHI khac o cho goi bookingFacade.autoConfirmCompletion() (danh dau autoConfirmed=true) va
     * gui them 1 SYSTEM message trung tinh (BOOKING_AUTO_CONFIRMED) cho CA HAI ben truoc tin
     * rieng Tasker, de Poster cung biet viec vua tu dong chuyen.
     */
    @Transactional
    public BookingSummary autoConfirmBookingCompletion(UUID applicationId) {
        long confirmedExtraTotal = extraCostService.getConfirmedExtraTotal(applicationId);
        BookingSummary summary = bookingFacade.autoConfirmCompletion(applicationId, confirmedExtraTotal);
        chatFacade.postSystemMessageIfOpen(applicationId, ChatSystemMessages.BOOKING_AUTO_CONFIRMED);
        if (summary.paymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            PlatformFeeObligationSummary obligation = bookingFacade.findByApplicationId(applicationId)
                    .flatMap(booking -> paymentFacade.findFeeObligation(booking.id()))
                    .orElseThrow(() -> new IllegalStateException(
                            "Application " + applicationId + " vua autoConfirmCompletion() xong nhung khong tao duoc nghia vu phi nen tang."));
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.platformFeeObligationCreated(obligation.amount(), obligation.dueAt()),
                    ChatAudience.TASKER);
        } else {
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.paymentReleased(summary.taskerNetAmount()), ChatAudience.TASKER);
        }
        return summary;
    }

    /**
     * Tasker nop ket qua lam lai (2026-11-09) - tach 2 buoc: BookingFacade.submitRework() (doi
     * trang thai Booking, mo cua so 48h), roi ComplaintFacade.recordReworkSubmission() (luu
     * checkedItems/note/anh vao thread khieu nai) - tranh circular bean dependency giua Booking
     * va Complaint (xem Javadoc BookingFacade.submitRework()).
     */
    @Transactional
    public BookingSummary submitRework(UUID applicationId, UUID actingTaskerId, List<String> checkedItems,
            String note, List<String> attachmentFileUrls) {
        BookingSummary summary = bookingFacade.submitRework(applicationId, actingTaskerId);
        complaintFacade.recordReworkSubmission(summary.id(), actingTaskerId, checkedItems, note,
                attachmentFileUrls);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.taskerSubmittedRework(resolveDisplayName(actingTaskerId)));
        return summary;
    }

    /**
     * Poster huy 1 lich hen dang CONFIRMED truoc gio hen (tinh nang moi 2026-11-11, quyet dinh
     * nguoi dung) - uy quyen thang cho BookingFacade.cancelByPoster() (da tu kiem tra quyen,
     * trang thai, cua so gio, dong bo Task ve OPEN, doi trang thai escrow neu co trong CUNG
     * transaction nay - xem Javadoc BookingFacade.cancelByPoster()). Khong goi
     * BookingFacade.payoutCancellationRefund() o day - buoc goi PayOS KHONG duoc nam trong
     * transaction, controller goi tiep buoc do SAU khi method nay tra ve, cung pattern voi
     * requestEscrowCheckoutLink()/confirmBookingCompletion() cho cac loi goi PayOS khac.
     */
    @Transactional
    public BookingSummary cancelBooking(UUID applicationId, UUID actingPosterId) {
        BookingSummary summary = bookingFacade.cancelByPoster(applicationId, actingPosterId);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.bookingCancelledByPoster(resolveDisplayName(actingPosterId)));
        return summary;
    }

    /**
     * Poster tu bam "Huy booking" SAU khi da qua gio hen vi Tasker chua bam "Toi da den noi" (V152,
     * 2026-12-17, quyet dinh nguoi dung) - uy quyen thang cho BookingFacade.cancelForNoShowByPoster()
     * (da tu kiem tra quyen/trang thai/gio hen, ghi vi pham Tasker trong CUNG transaction nay). Khong
     * goi BookingFacade.payoutCancellationRefund() o day, cung pattern voi cancelBooking().
     */
    @Transactional
    public BookingSummary cancelBookingForNoShow(UUID applicationId, UUID actingPosterId) {
        BookingSummary summary = bookingFacade.cancelForNoShowByPoster(applicationId, actingPosterId);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.bookingCancelledForNoShowByPoster(resolveDisplayName(actingPosterId)));
        return summary;
    }

    /**
     * He thong tu dong huy booking vi qua han ma Tasker chua bam "Toi da den noi" (V152, 2026-12-17,
     * quyet dinh nguoi dung) - goi tu BookingNoShowAutoCancelJob, KHONG co actingPosterId (khong ai
     * dang nhap). Nhan bookingId (khong phai applicationId) vi job doc truc tiep
     * BookingFacade.findNoShowCancelDue() chi co BookingSummary.id(); applicationId lay lai tu
     * summary tra ve de gui SYSTEM message. Cung mau autoConfirmBookingCompletion(): SYSTEM message
     * trung tinh cho CA HAI ben.
     */
    @Transactional
    public BookingSummary autoCancelBookingForNoShow(UUID bookingId) {
        BookingSummary summary = bookingFacade.cancelNoShowAutomatically(bookingId);
        chatFacade.postSystemMessageIfOpen(summary.applicationId(),
                ChatSystemMessages.BOOKING_CANCELLED_NO_SHOW_AUTOMATICALLY);
        return summary;
    }

    /**
     * Tasker tu huy giua chung (MOVING/ARRIVED/WORKING) vi ly do ca nhan (V152, 2026-12-17, quyet
     * dinh nguoi dung) - uy quyen thang cho BookingFacade.cancelMidJobByTasker() (da tu kiem tra
     * quyen/trang thai, doi escrow hold sang REFUNDED (tru FEE_ONLY_ESCROW)/ghi vi pham Tasker
     * trong CUNG transaction nay - PaymentFacade.refund() CHI doi trang thai, KHONG goi PayOS).
     * Controller goi tiep BookingFacade.payoutCancellationRefund() SAU khi method nay tra ve, cung
     * pattern voi cancelBooking()/cancelBookingForNoShow() (buoc goi PayOS khong duoc nam trong
     * transaction).
     */
    @Transactional
    public BookingSummary cancelBookingMidJob(UUID applicationId, UUID actingTaskerId) {
        BookingSummary summary = bookingFacade.cancelMidJobByTasker(applicationId, actingTaskerId);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.bookingCancelledMidJobByTasker(resolveDisplayName(actingTaskerId)));
        return summary;
    }

    /** Poster xac nhan ket qua lam lai dat yeu cau (2026-11-09) - uy quyen thang cho BookingFacade. */
    @Transactional
    public BookingSummary confirmRework(UUID applicationId, UUID actingPosterId) {
        BookingSummary summary = bookingFacade.confirmRework(applicationId, actingPosterId);
        chatFacade.postSystemMessageIfOpen(applicationId, ChatSystemMessages.posterConfirmedRework());
        return summary;
    }

    /**
     * Poster tu choi ket qua lam lai (2026-11-09) - Booking KHONG doi trang thai o day (van
     * IN_REWORK, cho den khi Admin ket luan vong 2 - xem Javadoc BookingFacade), CHI mo lai
     * khieu nai qua ComplaintFacade.reopenAfterRework(). Kiem tra quyen/trang thai truc tiep tren
     * BookingSummary (khong goi them BookingFacade.rejectRework() rieng - khong can, vi khong co
     * entity nao cua Booking phai doi).
     */
    @Transactional
    public BookingSummary rejectRework(UUID applicationId, UUID actingPosterId, String reason) {
        BookingSummary summary = bookingFacade.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!summary.posterId().equals(actingPosterId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (summary.status() != BookingStatus.IN_REWORK || summary.reworkSubmittedAt() == null) {
            throw new BusinessException(ErrorCode.BOOKING_NOT_IN_REWORK);
        }
        complaintFacade.reopenAfterRework(summary.id(), reason);
        chatFacade.postSystemMessageIfOpen(applicationId, ChatSystemMessages.posterRejectedRework(reason));
        return summary;
    }

    /**
     * Tasker xem nghia vu nop phi nen tang (luong "tra tien mat", quyet dinh nguoi dung
     * 2026-10-15) gan voi booking cua application nay - rong neu booking do la FULL_ESCROW (chua
     * tung tao nghia vu nao) hoac chua den luc confirmCompletion() tao ra. Nem BOOKING_NOT_FOUND
     * neu application chua tung co booking, FORBIDDEN neu actingTaskerId khong phai tasker cua
     * booking nay.
     */
    @Transactional(readOnly = true)
    public Optional<PlatformFeeObligationSummary> getPlatformFeeObligation(UUID applicationId, UUID actingTaskerId) {
        BookingSummary booking = bookingFacade.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!booking.taskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return paymentFacade.findFeeObligation(booking.id());
    }

    /**
     * Trang thai thanh toan THAT cua booking gan voi application nay - ca Poster lan Tasker deu
     * xem duoc (khac getPlatformFeeObligation() chi Tasker), dung de FE poll (5s, cung pattern
     * voi ThanhToanTamGiuPage.tsx) cho toi khi settled=true thi moi tick buoc "Thanh toan" va mo
     * khoa buoc "Danh gia" (xem Javadoc BookingFacade.isSettlementComplete()). Nem
     * BOOKING_NOT_FOUND neu application chua tung co booking, FORBIDDEN neu actingAccountId
     * khong phai Poster/Tasker cua booking nay.
     */
    @Transactional(readOnly = true)
    public BookingPayoutStatusResponse getPayoutStatus(UUID applicationId, UUID actingAccountId) {
        BookingSummary booking = bookingFacade.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!booking.posterId().equals(actingAccountId) && !booking.taskerId().equals(actingAccountId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        boolean settled = bookingFacade.isSettlementComplete(applicationId);
        if (booking.paymentMethod() == PaymentMethod.FEE_ONLY_ESCROW) {
            String feeStatus = paymentFacade.findFeeObligation(booking.id())
                    .map(obligation -> obligation.status().name())
                    .orElse(null);
            return new BookingPayoutStatusResponse(settled, null, feeStatus);
        }
        String withdrawStatus = paymentFacade.findPayoutStatus(booking.id())
                .map(withdraw -> withdraw.status().name())
                .orElse(null);
        return new BookingPayoutStatusResponse(settled, withdrawStatus, null);
    }

    /**
     * Tasker bam "Thanh toan" cho nghia vu phi nen tang - xin checkoutUrl PayOS, cung gate quyen
     * voi getPlatformFeeObligation(). KHONG @Transactional - goi PayOS qua
     * PaymentFacade.requestFeeObligationCheckoutLink().
     */
    public Optional<PlatformFeeObligationSummary> requestPlatformFeeObligationCheckoutLink(UUID applicationId,
            UUID actingTaskerId) {
        BookingSummary booking = bookingFacade.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (!booking.taskerId().equals(actingTaskerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return paymentFacade.requestFeeObligationCheckoutLink(booking.id());
    }

    /** Kiem tra task ton tai va thuoc ve dung Poster - gop 403/404 thanh TASK_NOT_FOUND, cung pattern voi TaskService.getTaskForOwner. */
    private Task requireOwnedTask(UUID posterId, UUID taskId) {
        return taskRepository.findById(taskId)
                .filter(task -> task.getPosterId().equals(posterId))
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
    }

    private TaskFeedItemResponse toFeedItem(Task task, String categoryName, List<String> imageUrls,
            Optional<TaskerLocationSummary> ownLocation) {
        UserProfileSummary poster = userFacade.findProfile(task.getPosterId()).orElse(null);
        Double distanceKm = ownLocation
                .map(loc -> GeoUtils.distanceKm(loc.lat(), loc.lng(), task.getLat(), task.getLng()))
                .orElse(null);
        return new TaskFeedItemResponse(task.getId(), task.getCategoryId(), categoryName, task.getTitle(),
                task.getDescription(), task.getAddressText(), task.getLat(), task.getLng(), task.getLocationType(),
                task.getArrivalNotes(), task.getSuppliesStatus(), task.getSuppliesNote(), task.getBudgetAmount(),
                task.getScheduledAt(), imageUrls, task.getPosterId(), poster != null ? poster.fullName() : null,
                poster != null ? poster.avatarUrl() : null, task.getCreatedAt(), distanceKm, task.isUrgent());
    }

    /**
     * "hasBooking" dung nghia - BUG DA SUA (bao cao nguoi dung 2026-10-15): truoc day CHI kiem tra
     * booking.isPresent(), nghia la ngay khi Poster bam "Chon nguoi nay" (TaskApplicationService.
     * confirm() tao Booking PENDING_ESCROW DONG BO, truoc khi biet co thanh toan thanh cong hay
     * khong - xem Javadoc confirm()), hasBooking da tra true ngay lap tuc: FE phia Tasker (dua
     * hoan toan vao hasBooking de quyet dinh hien PostAssignmentFlow) nhay thang sang "Dang thuc
     * hien" trong khi phia Poster van dung o "Ghep viec" (task.status con OPEN cho den khi webhook
     * PayOS xac nhan, xem finalizeAfterEscrowHeld()) - 2 ben lech trang thai. Te hon: neu Poster
     * thanh toan that bai (cancelAfterEscrowFailed() chi doi Booking.status -> CANCELLED, KHONG
     * dong cham Task/TaskApplication), hasBooking kieu cu VAN LA true mai mai - Tasker ket vinh
     * vien o PostAssignmentFlow voi 1 booking da chet, khong co duong nao roi lai duoc. Dinh nghia
     * lai: CHI tinh la "co booking" khi booking THAT SU dang song (khac PENDING_ESCROW - chua
     * thanh toan xong, va khac CANCELLED - da huy) - PENDING_ESCROW/CANCELLED coi nhu "chua duoc
     * chon" tu goc nhin FE, dung dong bo voi task.status con OPEN trong ca 2 truong hop do.
     */
    private boolean isActiveBooking(Optional<BookingSummary> booking) {
        return booking.map(BookingSummary::status)
                .filter(status -> status != BookingStatus.PENDING_ESCROW && status != BookingStatus.CANCELLED)
                .isPresent();
    }

    private TaskApplicationResponse toApplicationResponse(TaskApplication application) {
        String taskerName = resolveDisplayName(application.getTaskerId());
        String taskerAvatarUrl = userFacade.findProfile(application.getTaskerId()).map(UserProfileSummary::avatarUrl)
                .orElse(null);
        PriceSnapshot price = priceSnapshotFor(application.getId(), application.getTaskerId());
        Optional<BookingSummary> booking = bookingFacade.findByApplicationId(application.getId());
        return new TaskApplicationResponse(application.getId(), application.getTaskerId(), taskerName,
                taskerAvatarUrl, application.getProposedArrivalText(), application.getMessage(),
                application.getStatus(), application.getInitiatedBy(), application.getExpiresAt(),
                application.getCreatedAt(), application.getRespondedAt(), price.agreedAmount(), price.pendingAmount(),
                price.pendingProposalProposedBy(), isActiveBooking(booking), booking.map(BookingSummary::status).orElse(null),
                booking.map(BookingSummary::escrowExpiresAt).orElse(null),
                booking.map(BookingSummary::escrowStatus).orElse(null), toEventResponses(application),
                booking.map(BookingSummary::id).orElse(null), booking.map(BookingSummary::completedAt).orElse(null),
                booking.map(BookingSummary::paymentMethod).orElse(null),
                booking.map(BookingSummary::reworkDueAt).orElse(null),
                booking.map(BookingSummary::reworkSubmittedAt).orElse(null),
                booking.map(BookingSummary::reworkReviewDueAt).orElse(null),
                booking.map(BookingSummary::reworkCount).orElse(0),
                booking.map(BookingSummary::refundCompletedAt).orElse(null),
                booking.map(BookingSummary::cancellationReason).orElse(null));
    }

    /**
     * Lich su cac moc dang chu y cua 1 don (yeu cau nguoi dung 2026-10-06, banner thong bao tren
     * the ung vien). isNewSinceLastView chi tinh cho CREATED/WITHDRAWN (2 loai "thoang qua" -
     * TIME_RECONFIRMED/PRICE_PROPOSAL_ACCEPTED luon false, loai nay hien lien tuc toi khi bi thay
     * the boi 1 event moi hon, khong phu thuoc moc da xem) - so sanh occurredAt voi
     * task_applicant_read_states cua task nay (chi Poster tung mark-as-read, xem Javadoc
     * TaskApplicantReadStateRepository.findByTaskId). Chua co dong moc nao (Poster chua tung mo
     * trang nay) -> coi nhu "chua xem gi ca", moi event deu moi.
     */
    private List<TaskApplicationEventResponse> toEventResponses(TaskApplication application) {
        List<TaskApplicationEvent> events = applicationEventRepository
                .findByApplicationIdOrderByCreatedAtAsc(application.getId());
        if (events.isEmpty()) {
            return List.of();
        }
        Instant lastReadAt = applicantReadStateRepository.findByTaskId(application.getTaskId())
                .map(TaskApplicantReadState::getLastReadAt).orElse(null);
        // PRICE_PROPOSAL_REJECTED chi la moc noi bo de suy ra ly do cho xac nhan (ApplicationReconfirmReasonResolver),
        // khong tra ra banner cho FE (Poster tu thao tac nen khong can banner, 2026-11-06).
        return events.stream().filter(event -> event.getEventType() != TaskApplicationEventType.PRICE_PROPOSAL_REJECTED)
                .map(event -> {
            boolean ephemeral = event.getEventType() == TaskApplicationEventType.CREATED
                    || event.getEventType() == TaskApplicationEventType.WITHDRAWN;
            boolean isNew = ephemeral && (lastReadAt == null || event.getCreatedAt().isAfter(lastReadAt));
            return new TaskApplicationEventResponse(event.getEventType(), event.getCreatedAt(), event.getAmount(),
                    event.getActor(), event.getRefTaskEditEventId() != null, isNew);
        }).toList();
    }

    /**
     * Poster vua roi trang "Chi tiet cong viec" cua task nay - doi moc da xem sang bay gio, cac
     * event CREATED/WITHDRAWN tu day tro ve truoc het tinh la "moi" o lan xem tiep theo (yeu cau
     * nguoi dung 2026-10-06). Upsert (tao dong dau tien neu chua co, xem Javadoc
     * TaskApplicantReadState).
     */
    @Transactional
    public void markApplicantsViewed(UUID posterId, UUID taskId) {
        requireOwnedTask(posterId, taskId);
        Instant now = clock.instant();
        TaskApplicantReadState state = applicantReadStateRepository.findByTaskIdAndAccountId(taskId, posterId)
                .orElse(null);
        if (state == null) {
            applicantReadStateRepository.save(TaskApplicantReadState.of(UUID.randomUUID(), taskId, posterId, now));
        } else {
            state.markReadAt(now);
        }
    }

    /**
     * Gia da chot (neu co), gia dang cho quyet dinh (neu co), nguon goc de xuat dang cho (ai
     * tao) va thoi diem tao de xuat dang cho cho 1 application - xem Javadoc
     * TaskApplicationResponse. pendingAt them 2026-10-13 (yeu cau nguoi dung) - chi
     * MyApplicationResponse dung de sap xep thu tu banner thong bao tren the "Viec cua toi" theo
     * thoi gian xay ra that, TaskApplicationResponse (phia Poster) khong dung toi field nay.
     */
    private record PriceSnapshot(Long agreedAmount, Long pendingAmount,
            TaskApplicationInitiator pendingProposalProposedBy, Instant pendingAt) {
    }

    /**
     * Doc task_price_history (module nay so huu) de suy ra cac gia tri hien thi cho 1
     * application: "gia da chot" la dong ACCEPTED gan nhat (khong bao gio sai vi Dong y la hanh
     * dong khong dao nguoc). "Gia dang cho" chi tin duoc SAU KHI da hoi
     * ChatFacade.hasPendingProposal() - tu rieng bang nay khong the phan biet "dong NULL la dang
     * cho" voi "dong NULL la tan du cua 1 lan Tu choi/Thu hoi truoc do" (ca 2 deu accepted_at
     * NULL, xem Javadoc TaskPriceHistory). Neu dang co dung 1 de xuat PROPOSED (bat buoc theo dac
     * ta), dong moi nhat trong bang chinh la de xuat do - tu do suy ra nguoi tao bang cach so sanh
     * voi taskerId (trung la TASKER, khac la POSTER), chi de FE doi nhan/thong bao, KHONG dung de
     * goi API accept/reject (hanh dong do van chi lam duoc trong khung chat, xem
     * PriceProposalCard.tsx).
     */
    private PriceSnapshot priceSnapshotFor(UUID applicationId, UUID taskerId) {
        Long agreed = priceHistoryRepository
                .findTopByApplicationIdAndAcceptedAtIsNotNullOrderByAcceptedAtDesc(applicationId)
                .map(TaskPriceHistory::getAmount).orElse(null);
        if (!chatFacade.hasPendingProposal(applicationId, ChatMessageType.PRICE_PROPOSAL)) {
            return new PriceSnapshot(agreed, null, null, null);
        }
        TaskPriceHistory latest = priceHistoryRepository.findTopByApplicationIdOrderByCreatedAtDesc(applicationId)
                .orElse(null);
        if (latest == null) {
            return new PriceSnapshot(agreed, null, null, null);
        }
        TaskApplicationInitiator proposedBy = latest.getCreatedByAccountId().equals(taskerId)
                ? TaskApplicationInitiator.TASKER
                : TaskApplicationInitiator.POSTER;
        return new PriceSnapshot(agreed, latest.getAmount(), proposedBy, latest.getCreatedAt());
    }

    /**
     * Toan bo lich su gia (chi ghi them) cua 1 application - ca Poster va Tasker cua don do xem
     * duoc (dung cho man "Lich su gia"), 403 nguoi khac. Khong gioi han theo trang thai task/
     * don - lich su van xem lai duoc ke ca sau khi da dong/huy, dung tinh than "ban ghi lam can
     * cu khi co khieu nai" (dac ta muc 12).
     */
    @Transactional(readOnly = true)
    public List<TaskPriceHistoryEntryResponse> listPriceHistory(UUID requesterAccountId, UUID applicationId) {
        TaskApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        Task task = taskRepository.findById(application.getTaskId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        boolean isParty = requesterAccountId.equals(task.getPosterId())
                || requesterAccountId.equals(application.getTaskerId());
        if (!isParty) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        List<TaskPriceHistory> history = priceHistoryRepository.findByApplicationIdOrderByCreatedAtAsc(applicationId);
        Map<UUID, ProposalStatus> statusByHistoryId = chatFacade.findProposalStatusesByPriceHistoryIds(
                history.stream().map(TaskPriceHistory::getId).collect(Collectors.toSet()));
        return history.stream()
                .map(entry -> toPriceHistoryEntryResponse(entry, statusByHistoryId.get(entry.getId())))
                .toList();
    }

    /**
     * proposalStatus doc tu ChatFacade.findProposalStatusesByPriceHistoryIds() (xem Javadoc
     * TaskPriceHistoryEntryResponse) - mac dinh PROPOSED neu vi ly do nao do khong tim thay dong
     * chat_messages tuong ung (khong nen xay ra, an toan hon la nem loi 500 cho man lich su).
     */
    private TaskPriceHistoryEntryResponse toPriceHistoryEntryResponse(TaskPriceHistory history,
            ProposalStatus proposalStatus) {
        String acceptedByName = history.getAcceptedByAccountId() != null
                ? resolveDisplayName(history.getAcceptedByAccountId())
                : null;
        return new TaskPriceHistoryEntryResponse(history.getId(), history.getChangeType(), history.getAmount(),
                history.getNote(), history.getCreatedByAccountId(), resolveDisplayName(history.getCreatedByAccountId()),
                history.getCreatedAt(), history.getAcceptedByAccountId(), acceptedByName, history.getAcceptedAt(),
                proposalStatus != null ? proposalStatus : ProposalStatus.PROPOSED);
    }

    private String resolveDisplayName(UUID accountId) {
        return userFacade.findProfile(accountId).map(UserProfileSummary::fullName).orElse(null);
    }

    private Map<UUID, String> activeCategoryNameById() {
        return userFacade.listActiveServiceCategories().stream()
                .collect(Collectors.toMap(ServiceCategorySummary::id, ServiceCategorySummary::name));
    }

    private Map<UUID, List<String>> imageUrlsByTaskId(List<UUID> taskIds) {
        return imageRepository.findByTaskIdInOrderByDisplayOrderAsc(taskIds).stream()
                .collect(Collectors.groupingBy(TaskImage::getTaskId,
                        Collectors.mapping(TaskImage::getImageUrl, Collectors.toList())));
    }
}
