package vn.taskconnect.task.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.ai.api.AiFacade;
import vn.taskconnect.ai.api.dto.CategoryClassificationRequest;
import vn.taskconnect.ai.api.dto.CategoryClassificationResult;
import vn.taskconnect.ai.api.dto.ClarifyingAnswerInput;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionRequest;
import vn.taskconnect.ai.api.dto.ImageTaskSuggestionResult;
import vn.taskconnect.ai.api.dto.RefineDescriptionRequest;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatAudience;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.chat.api.PendingRescheduleProposal;
import vn.taskconnect.chat.api.ProposalStatus;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.ExtraCostBatchStatus;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskAiFlagReason;
import vn.taskconnect.task.api.TaskEditableField;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.event.TaskApplicationRejectedByAdminEvent;
import vn.taskconnect.task.api.event.TaskCancelledEvent;
import vn.taskconnect.task.api.event.TaskRejectedByAdminEvent;
import vn.taskconnect.task.api.event.TaskTimeChangedEvent;
import vn.taskconnect.task.api.event.UrgentTaskPostedEvent;
import vn.taskconnect.task.dto.request.AnalyzeTaskImageRequest;
import vn.taskconnect.task.dto.request.CancelTaskRequest;
import vn.taskconnect.task.dto.request.CreateTaskRequest;
import vn.taskconnect.task.dto.request.RefineClarifyingAnswersRequest;
import vn.taskconnect.task.dto.request.RejectTaskRequest;
import vn.taskconnect.task.dto.request.UpdateTaskRequest;
import vn.taskconnect.task.dto.response.ClarifyingQuestionResponse;
import vn.taskconnect.task.dto.response.RefineClarifyingAnswersResponse;
import vn.taskconnect.task.api.TaskApplicationEventType;
import vn.taskconnect.task.dto.response.TaskImageSuggestionResponse;
import vn.taskconnect.task.dto.response.TaskResponse;
import vn.taskconnect.task.dto.response.TaskReviewSummaryResponse;
import vn.taskconnect.task.dto.response.TimeChangeSummaryResponse;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.entity.TaskApplicationEvent;
import vn.taskconnect.task.entity.TaskEditChange;
import vn.taskconnect.task.entity.TaskEditEvent;
import vn.taskconnect.task.entity.TaskExtraCostBatch;
import vn.taskconnect.task.entity.TaskImage;
import vn.taskconnect.task.entity.TaskPriceHistory;
import vn.taskconnect.task.infrastructure.TaskImageFetcher;
import vn.taskconnect.task.repository.TaskApplicantReadStateRepository;
import vn.taskconnect.task.repository.TaskApplicationEventRepository;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskEditChangeRepository;
import vn.taskconnect.task.repository.TaskEditEventRepository;
import vn.taskconnect.task.repository.TaskExtraCostBatchRepository;
import vn.taskconnect.task.repository.TaskImageRepository;
import vn.taskconnect.task.repository.TaskPosterViewStateRepository;
import vn.taskconnect.task.repository.TaskPriceHistoryRepository;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Nghiep vu dang viec (UC06 toi gian, dot 1): tao, xem danh sach cong viec cua chinh minh, xem
 * chi tiet mot cong viec (chi chu task), va tu UC07 sua/huy khi con OPEN/PENDING_REVIEW (xem
 * cancelTask()/updateTask()). Theo doi lich su trang thai (UC08) va ung tuyen/xac nhan Tasker
 * (UC10/UC11) o TaskApplicationService - xem docs/PROGRESS-TASK-POSTER-MODULE.md.
 */
@Service
public class TaskService {

    /** Toi da 5 anh minh hoa moi cong viec - kiem tra o day, khong o rang buoc DB (xem V18 migration). */
    private static final int MAX_IMAGES = 5;

    /**
     * Mac dinh khi request khong gui estimatedWorkersNeeded (FE dot nay khong con o nhap,
     * luon gui 1 - xem docs/PROGRESS-TASK-POSTER-MODULE.md). Chi de hien thi, khong co nghia
     * he thong, xem Javadoc Task.estimatedWorkersNeeded.
     */
    private static final int DEFAULT_ESTIMATED_WORKERS_NEEDED = 1;

    /**
     * Cac tieu chi SUSPICIOUS da chot voi nguoi dung (bo nhom "ne escrow" - da chan cung o
     * tang luong tien theo GUARDRAIL #2, khong can AI phat hien lai qua text). Ma (code) dung
     * de khop nguoc ket qua Groq tra ve sang TaskAiFlagReason, xem classifyAndFlag().
     */
    private static final List<CategoryClassificationRequest.SuspiciousCriterion> SUSPICIOUS_CRITERIA = List.of(
            new CategoryClassificationRequest.SuspiciousCriterion("UNSAFE",
                    "Yeu cau viec nguy hiem/trai phep ngoai pham vi dien-nuoc dan dung, vi du cau dien "
                            + "trom, dau noi luoi dien khong qua dang ky, pha khoa dong ho nuoc"),
            new CategoryClassificationRequest.SuspiciousCriterion("SPAM",
                    "Dau hieu spam/tai khoan rac: mo ta rong hoac lap tu khoa vo nghia, gia bat thuong "
                            + "(qua cao hoac 0 dong)"),
            new CategoryClassificationRequest.SuspiciousCriterion("HARASSMENT",
                    "Ngon tu phan cam/quay roi/phan biet doi xu, vi du cong kich ca nhan, phan biet vung "
                            + "mien hoac gioi tinh trong yeu cau"));

    private static final Map<String, TaskAiFlagReason> SUSPICIOUS_REASON_BY_CODE = Map.of(
            "UNSAFE", TaskAiFlagReason.SUSPICIOUS_UNSAFE,
            "SPAM", TaskAiFlagReason.SUSPICIOUS_SPAM,
            "HARASSMENT", TaskAiFlagReason.SUSPICIOUS_HARASSMENT);

    /**
     * Hai trang thai duy nhat Poster con tu sua/huy duoc (UC07). Tu ASSIGNED tro di: huy qua
     * UC14 (dong thuan hai ben, ngoai pham vi UC07), doi lich qua RESCHEDULE_PROPOSAL (module
     * Chat) - khong dung duong updateTask()/cancelTask() nay nua.
     */
    private static final Set<TaskStatus> POSTER_EDITABLE_STATUSES = EnumSet.of(TaskStatus.OPEN,
            TaskStatus.PENDING_REVIEW);

    /**
     * Trang thai don con "song", dung cho: cascade sang CANCELLED khi Poster huy ca cong viec
     * (UC07) - dong bo voi isStillActiveForCascade() cua UC11 (TaskApplicationService). Cong them
     * TIME_CHANGED_NEEDS_RECONFIRM (don cung dang cho phan hoi, khong khac gi PENDING ve ban chat
     * "chua ket thuc").
     */
    private static final Set<TaskApplicationStatus> ACTIVE_STATUSES_ON_TASK_CANCEL = EnumSet.of(
            TaskApplicationStatus.PENDING, TaskApplicationStatus.INQUIRING, TaskApplicationStatus.INVITED,
            TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);

    /**
     * Don dang "cho quyet dinh that su" cua Poster - PENDING hoac TIME_CHANGED_NEEDS_RECONFIRM
     * (van la 1 don PENDING ve ban chat, chi dang tam gan co "cho Tasker xac nhan lai gio" - khac
     * INQUIRING/INVITED la loi hoi truoc/moi truoc, CHUA phai don ung tuyen chinh thuc). Dung khoa
     * FULL_LOCK_FIELDS - yeu cau nguoi dung 2026-09-30 (vong 2, sau khi phat hien khoa ca vat tu
     * boi INQUIRING lam mat luon SYSTEM message bao Poster sua viec cho kenh INQUIRING/INVITED).
     */
    private static final Set<TaskApplicationStatus> PENDING_LIKE_STATUSES = EnumSet.of(
            TaskApplicationStatus.PENDING, TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM);

    /**
     * Vat tu (Tang 2) CHI khoa khi co don PENDING_LIKE_STATUSES - INQUIRING/INVITED khong khoa
     * (van sua duoc, van con SYSTEM message "Poster vừa cập nhật..." cho 2 trang thai nay).
     */
    private static final Set<TaskEditableField> FULL_LOCK_FIELDS = EnumSet.of(TaskEditableField.SUPPLIES_STATUS,
            TaskEditableField.SUPPLIES_NOTE);

    /**
     * Ngan sach (Tang 2) khoa RONG hon vat tu - CA ACTIVE_STATUSES_ON_TASK_CANCEL (tinh them
     * INQUIRING/INVITED), vi nhay cam hon: doi gia luc dang co nguoi hoi/duoc moi de dua ra quyet
     * dinh la khong cong bang cho ho (yeu cau nguoi dung 2026-09-30, vong 1).
     */
    private static final Set<TaskEditableField> BROAD_LOCK_FIELDS = EnumSet.of(TaskEditableField.BUDGET_AMOUNT);

    private final TaskRepository taskRepository;
    private final TaskImageRepository imageRepository;
    private final TaskApplicationRepository applicationRepository;
    private final TaskEditEventRepository editEventRepository;
    private final TaskEditChangeRepository editChangeRepository;
    private final TaskApplicationEventRepository applicationEventRepository;
    private final ApplicationReconfirmReasonResolver reconfirmReasonResolver;
    private final TaskScheduleGuard scheduleGuard;
    private final TaskUrgencyPolicy urgencyPolicy;
    private final UserFacade userFacade;
    private final AiFacade aiFacade;
    private final TaskImageFetcher imageFetcher;
    private final ChatFacade chatFacade;
    private final BookingFacade bookingFacade;
    private final TaskExtraCostBatchRepository extraCostBatchRepository;
    private final TaskApplicantReadStateRepository applicantReadStateRepository;
    private final TaskPosterViewStateRepository posterViewStateRepository;
    private final TaskPriceHistoryRepository priceHistoryRepository;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;

    public TaskService(TaskRepository taskRepository, TaskImageRepository imageRepository,
            TaskApplicationRepository applicationRepository, TaskEditEventRepository editEventRepository,
            TaskEditChangeRepository editChangeRepository, TaskApplicationEventRepository applicationEventRepository,
            UserFacade userFacade, AiFacade aiFacade, TaskImageFetcher imageFetcher, ChatFacade chatFacade,
            BookingFacade bookingFacade, TaskExtraCostBatchRepository extraCostBatchRepository,
            TaskApplicantReadStateRepository applicantReadStateRepository,
            TaskPosterViewStateRepository posterViewStateRepository, TaskPriceHistoryRepository priceHistoryRepository,
            ApplicationReconfirmReasonResolver reconfirmReasonResolver, TaskScheduleGuard scheduleGuard,
            TaskUrgencyPolicy urgencyPolicy, Clock clock, ApplicationEventPublisher eventPublisher) {
        this.reconfirmReasonResolver = reconfirmReasonResolver;
        this.scheduleGuard = scheduleGuard;
        this.urgencyPolicy = urgencyPolicy;
        this.taskRepository = taskRepository;
        this.imageRepository = imageRepository;
        this.applicationRepository = applicationRepository;
        this.editEventRepository = editEventRepository;
        this.editChangeRepository = editChangeRepository;
        this.applicationEventRepository = applicationEventRepository;
        this.userFacade = userFacade;
        this.aiFacade = aiFacade;
        this.imageFetcher = imageFetcher;
        this.chatFacade = chatFacade;
        this.bookingFacade = bookingFacade;
        this.extraCostBatchRepository = extraCostBatchRepository;
        this.applicantReadStateRepository = applicantReadStateRepository;
        this.posterViewStateRepository = posterViewStateRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.clock = clock;
        this.eventPublisher = eventPublisher;
    }

    /**
     * So don ung tuyen "moi" cua 1 task - createdAt SAU lastReadAt (xem Javadoc
     * TaskResponse.newApplicantCount). lastReadAt null (Poster chua tung mo trang chi tiet task
     * nay) coi TAT CA don trong applications la moi. Dung application.getCreatedAt() (KHONG query
     * rieng task_application_events) vi event CREATED luon duoc tao voi occurredAt = application.
     * getCreatedAt() (xem TaskApplicationService.apply()), nen 2 gia tri nay luon khop nhau.
     */
    private static int countNewApplicants(List<TaskApplication> applications, Instant lastReadAt) {
        if (applications.isEmpty()) {
            return 0;
        }
        return (int) applications.stream()
                .filter(application -> lastReadAt == null || application.getCreatedAt().isAfter(lastReadAt))
                .count();
    }

    /**
     * Dem so don (gom theo taskId) dang co 1 de xuat gia PROPOSED do CHINH TASKER tao, Poster
     * chua Dong y/Tu choi (2026-10-13, yeu cau nguoi dung - the "Viec cua toi" ben Poster) -
     * dung cho TaskResponse.pendingPriceProposalCount. CHI tinh de xuat Tasker gui (Poster tu
     * de xuat gia cho chinh minh thi khong can bao "ban can xu ly"). Lay dong task_price_history
     * MOI NHAT cua tung application roi xac nhan lai qua
     * ChatFacade.findProposalStatusesByPriceHistoryIds() - 1 lan goi duy nhat cho CA tap
     * application dau vao, tranh N+1 khi dung cho danh sach nhieu task (xem Javadoc
     * TaskPriceHistoryRepository.findTopByApplicationIdOrderByCreatedAtDesc ve ly do khong the
     * tu rieng bang nay suy ra "dang cho").
     */
    private Map<UUID, Integer> pendingPriceProposalCountByTaskId(List<TaskApplication> applications) {
        if (applications.isEmpty()) {
            return Map.of();
        }
        List<UUID> applicationIds = applications.stream().map(TaskApplication::getId).toList();
        Map<UUID, TaskApplication> applicationById = applications.stream()
                .collect(Collectors.toMap(TaskApplication::getId, a -> a));
        Map<UUID, TaskPriceHistory> latestByApplicationId = priceHistoryRepository
                .findByApplicationIdIn(applicationIds).stream()
                .collect(Collectors.toMap(TaskPriceHistory::getApplicationId, h -> h,
                        (a, b) -> a.getCreatedAt().isAfter(b.getCreatedAt()) ? a : b));
        if (latestByApplicationId.isEmpty()) {
            return Map.of();
        }
        Map<UUID, ProposalStatus> statusByHistoryId = chatFacade.findProposalStatusesByPriceHistoryIds(
                latestByApplicationId.values().stream().map(TaskPriceHistory::getId).collect(Collectors.toSet()));
        Map<UUID, Integer> countByTaskId = new HashMap<>();
        latestByApplicationId.forEach((applicationId, latest) -> {
            TaskApplication application = applicationById.get(applicationId);
            if (application == null) {
                return;
            }
            boolean pendingFromTasker = statusByHistoryId.get(latest.getId()) == ProposalStatus.PROPOSED
                    && latest.getCreatedByAccountId().equals(application.getTaskerId());
            if (pendingFromTasker) {
                countByTaskId.merge(application.getTaskId(), 1, Integer::sum);
            }
        });
        return countByTaskId;
    }

    /**
     * Tao mot cong viec moi cho Poster dang goi. Validate categoryId ton tai va con active
     * qua UserFacade (khong duoc tu JOIN bang user_service_categories, xem
     * .claude/rules/00-architecture.md). lat/lng bat buoc kiem tra thu cong o day (khong
     * phai Bean Validation) de nem dung TSK-400-MISSING_LOCATION. Task tao xong chuyen thang
     * OPEN ngay (xem Task.createOpen(), quyet dinh da chot voi nguoi dung cho dot nay) - AI
     * phan loai category (classifyAndFlag()) chi gan co hau kiem, KHONG doi trang thai nay,
     * dung theo co che hau kiem hoan toan da chot (xem .claude/rules/15-ai-module.md).
     */
    @Transactional
    public TaskResponse createTask(UUID posterId, CreateTaskRequest request) {
        List<ServiceCategorySummary> categories = userFacade.listActiveServiceCategories();
        ServiceCategorySummary category = categories.stream()
                .filter(candidate -> candidate.id().equals(request.categoryId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.CATEGORY_NOT_FOUND));
        if (request.lat() == null || request.lng() == null) {
            throw new BusinessException(ErrorCode.MISSING_LOCATION);
        }
        List<String> imageUrls = request.imageUrls() == null ? List.of() : request.imageUrls();
        if (imageUrls.size() > MAX_IMAGES) {
            throw new BusinessException(ErrorCode.TOO_MANY_TASK_IMAGES);
        }

        Instant now = clock.instant();
        // Gio hen (neu co) phai cach luc dang it nhat task_min_lead_minutes (2026-11-13) - viec moi luon OPEN.
        scheduleGuard.requireLeadTime(request.scheduledAt(), now);
        int estimatedWorkersNeeded = request.estimatedWorkersNeeded() != null
                ? request.estimatedWorkersNeeded() : DEFAULT_ESTIMATED_WORKERS_NEEDED;
        Task task = Task.createOpen(UUID.randomUUID(), posterId, request.categoryId(), request.title(),
                request.description(), request.addressText(), request.lat(), request.lng(), request.locationType(),
                request.arrivalNotes(), request.suppliesStatus(), request.suppliesNote(), request.budgetAmount(),
                request.scheduledAt(), estimatedWorkersNeeded, now);
        classifyAndFlag(task, request.description(), categories);
        // Viec gap tu suy ra tu gio hen (2026-11-15, xem TaskUrgencyPolicy) - gan nhan truoc khi luu.
        task.applyUrgency(urgencyPolicy.isUrgent(task.getScheduledAt(), now));
        taskRepository.save(task);
        if (task.isUrgent()) {
            // Bao cac Tasker bat "Nhan viec gap" co nang luc phu hop (Notification lang nghe sau khi commit).
            eventPublisher.publishEvent(new UrgentTaskPostedEvent(task.getId(), posterId, request.categoryId()));
        }

        List<TaskImage> savedImages = saveImages(task.getId(), imageUrls);
        // Task vua tao luon OPEN - khong co booking, needsPosterAction luon false, finalAmount/
        // taskerName/timeChangeSummary null (chua tung bi sua), newApplicantCount luon 0 (chua ai
        // ung tuyen), posterHasViewed luon false (chua tung mo lai trang chi tiet sau khi dang),
        // pendingPriceProposalCount luon 0 (chua co don nao nen chua co de xuat gia nao ca).
        return TaskResponse.from(task, category.name(),
                savedImages.stream().map(TaskImage::getImageUrl).toList(), 0, 0, false, false, null,
                TaskResponse.PosterActionState.NONE, null, null, null, 0, false, 0, null, null);
    }

    /**
     * Goi y dien form dang viec (tieu de/mo ta/danh muc) tu MOT anh minh hoa da tai len S3
     * truoc do (function 1 - "tro ly dien form", xem .claude/rules/15-ai-module.md). KHONG goi
     * y gia/lich ranh - anh khong the hien thi hai thu nay (quyet dinh da chot voi nguoi dung).
     * Day CHI la goi y, khong rang buoc gi trang thai cong viec; phan loai category CHINH THUC
     * van chay lai luc submit tren mo ta CUOI CUNG (xem classifyAndFlag()), khong tai su dung
     * ket qua o day. Nem INVALID_TASK_IMAGE_URL neu imageUrl khong thuoc dung prefix cua chinh
     * Poster dang goi (chan xem/phan tich anh cua nguoi khac, chan SSRF - xem TaskImageFetcher).
     * Tra ve available=false (KHONG nem loi) neu AI het quota/loi mang - khong chan Poster tiep
     * tuc dien tay, dung tinh than "AI khong bao gio la quyet dinh cuoi, khong chan luong chinh".
     */
    @Transactional(readOnly = true)
    public TaskImageSuggestionResponse analyzeTaskImage(UUID posterId, AnalyzeTaskImageRequest request) {
        Optional<TaskImageFetcher.FetchedImage> fetched = imageFetcher.fetchOwnedTaskImage(posterId, request.imageUrl());
        if (fetched.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_TASK_IMAGE_URL);
        }
        List<ServiceCategorySummary> categories = userFacade.listActiveServiceCategories();
        Optional<ImageTaskSuggestionResult> result = aiFacade.suggestTaskFromImage(
                new ImageTaskSuggestionRequest(fetched.get().bytes(), fetched.get().mimeType(), toCandidates(categories)));
        if (result.isEmpty()) {
            return TaskImageSuggestionResponse.unavailable();
        }
        ImageTaskSuggestionResult suggestion = result.get();
        CategoryClassificationResult category = suggestion.category();
        UUID suggestedCategoryId = null;
        int confidence = 0;
        if (category != null && category.outcome() == CategoryClassificationResult.ClassificationOutcome.CATEGORY) {
            suggestedCategoryId = categories.stream()
                    .filter(c -> c.code().equals(category.candidateId()))
                    .findFirst()
                    .map(ServiceCategorySummary::id)
                    .orElse(null);
            confidence = suggestedCategoryId != null ? category.confidence() : 0;
        }
        List<ClarifyingQuestionResponse> clarifyingQuestions = suggestion.clarifyingQuestions() == null
                ? List.of()
                : suggestion.clarifyingQuestions().stream()
                        .map(q -> new ClarifyingQuestionResponse(q.key(), q.text(), q.placeholder()))
                        .toList();
        return new TaskImageSuggestionResponse(true, suggestion.title(), suggestion.description(),
                suggestedCategoryId, confidence, clarifyingQuestions);
    }

    /**
     * Gop mo ta hien tai tren form voi cac cau tra loi Poster vua dien trong modal "Hoi them"
     * (xem analyzeTaskImage() o tren) thanh MOT doan mo ta hoan chinh do AI viet lai (function 4
     * phan "viet lai", xem .claude/rules/15-ai-module.md) - thay vi Poster tu doc cau tra loi
     * tho cua minh ghep thanh "{key}: {answer}." vao cuoi o Mo ta. CHI la goi y, Poster van xem
     * va sua truoc khi dang. Tra ve available=false (KHONG nem loi) neu AI het quota/loi mang -
     * FE tu fallback ve cach ghep tho nhu truoc, khong chan Poster tiep tuc.
     */
    @Transactional(readOnly = true)
    public RefineClarifyingAnswersResponse refineClarifyingAnswers(RefineClarifyingAnswersRequest request) {
        if (request.answers().isEmpty()) {
            return RefineClarifyingAnswersResponse.unavailable();
        }
        List<ClarifyingAnswerInput> answers = request.answers().stream()
                .map(a -> new ClarifyingAnswerInput(a.questionText(), a.answer()))
                .toList();
        Optional<String> refined = aiFacade.refineTaskDescription(
                new RefineDescriptionRequest(request.originalDescription(), answers));
        return refined.map(text -> new RefineClarifyingAnswersResponse(true, text))
                .orElseGet(RefineClarifyingAnswersResponse::unavailable);
    }

    /** Danh sach cong viec da dang cua chinh Poster dang goi, moi dang gan day nhat truoc. */
    @Transactional(readOnly = true)
    public List<TaskResponse> getMyTasks(UUID posterId) {
        List<Task> tasks = taskRepository.findByPosterIdOrderByCreatedAtDesc(posterId);
        if (tasks.isEmpty()) {
            return List.of();
        }
        List<UUID> taskIds = tasks.stream().map(Task::getId).toList();
        Map<UUID, String> categoryNameById = activeCategoryNameById();
        Map<UUID, List<String>> imageUrlsByTaskId = imageRepository
                .findByTaskIdInOrderByDisplayOrderAsc(taskIds).stream()
                .collect(Collectors.groupingBy(TaskImage::getTaskId,
                        Collectors.mapping(TaskImage::getImageUrl, Collectors.toList())));
        Map<UUID, Long> pendingCountByTaskId = applicationRepository
                .findByTaskIdInAndStatus(taskIds, TaskApplicationStatus.PENDING).stream()
                .collect(Collectors.groupingBy(TaskApplication::getTaskId, Collectors.counting()));
        // So don INQUIRING hang loat - dung o the "Viec cua toi" khi task con OPEN (xem Javadoc
        // TaskResponse.inquiringApplicantCount).
        Map<UUID, Long> inquiringCountByTaskId = applicationRepository
                .findByTaskIdInAndStatus(taskIds, TaskApplicationStatus.INQUIRING).stream()
                .collect(Collectors.groupingBy(TaskApplication::getTaskId, Collectors.counting()));
        // budgetLocked hang loat - taskId nao co it nhat 1 don thuoc ACTIVE_STATUSES_ON_TASK_CANCEL
        // (RONG hon pendingCountByTaskId o tren, tinh ca INQUIRING/INVITED/TIME_CHANGED_NEEDS_RECONFIRM).
        Set<UUID> budgetLockedTaskIds = applicationRepository
                .findByTaskIdInAndStatusIn(taskIds, ACTIVE_STATUSES_ON_TASK_CANCEL).stream()
                .map(TaskApplication::getTaskId)
                .collect(Collectors.toSet());
        // suppliesLocked hang loat - HEP hon budgetLockedTaskIds, chi tinh PENDING_LIKE_STATUSES
        // (khong tinh INQUIRING/INVITED, xem Javadoc TaskResponse.suppliesLocked).
        Set<UUID> suppliesLockedTaskIds = applicationRepository
                .findByTaskIdInAndStatusIn(taskIds, PENDING_LIKE_STATUSES).stream()
                .map(TaskApplication::getTaskId)
                .collect(Collectors.toSet());
        // newApplicantCount hang loat (2026-10-10, yeu cau nguoi dung) - moc da xem cua tung task
        // (khong co dong nao coi nhu chua tung xem, xem Javadoc countNewApplicants) va TOAN BO don
        // (moi trang thai, loai dong "vo chua" external invite) gom theo taskId de dem so don
        // createdAt sau moc do.
        Map<UUID, Instant> lastReadAtByTaskId = applicantReadStateRepository.findByTaskIdIn(taskIds).stream()
                .collect(Collectors.toMap(state -> state.getTaskId(), state -> state.getLastReadAt()));
        Map<UUID, List<TaskApplication>> applicationsByTaskId = applicationRepository
                .findByTaskIdInAndExternalInviteRefIsNull(taskIds).stream()
                .collect(Collectors.groupingBy(TaskApplication::getTaskId));
        // posterHasViewed hang loat (2026-10-10, yeu cau nguoi dung) - taskId nao da co dong
        // task_poster_view_states la da tung duoc Poster mo chi tiet (xem Javadoc
        // TaskResponse.posterHasViewed).
        Set<UUID> viewedTaskIds = posterViewStateRepository.findByTaskIdIn(taskIds).stream()
                .map(state -> state.getTaskId())
                .collect(Collectors.toSet());
        // pendingPriceProposalCount hang loat (2026-10-13, yeu cau nguoi dung) - tinh 1 lan cho
        // TOAN BO don cua TAT CA task trong trang nay, tranh goi ChatFacade rieng cho tung task.
        Map<UUID, Integer> pendingPriceProposalCountByTaskId = pendingPriceProposalCountByTaskId(
                applicationsByTaskId.values().stream().flatMap(List::stream).toList());
        // Booking tung task + de xuat doi lich dang cho (2026-10-27, thong bao cu the tren the viec)
        // - tinh 1 lan cho CA danh sach, chi cho task ASSIGNED vi chi luc do moi doi lich duoc.
        Map<UUID, Optional<BookingSummary>> bookingByTaskId = tasks.stream()
                .collect(Collectors.toMap(Task::getId, this::resolveBooking));
        Map<UUID, PendingRescheduleProposal> pendingRescheduleByApplicationId = pendingRescheduleProposalsFor(
                tasks.stream().filter(task -> task.getStatus() == TaskStatus.ASSIGNED)
                        .map(task -> bookingByTaskId.get(task.getId()))
                        .flatMap(Optional::stream)
                        .map(BookingSummary::applicationId)
                        .collect(Collectors.toSet()));
        return tasks.stream()
                .map(task -> {
                    Optional<BookingSummary> booking = bookingByTaskId.get(task.getId());
                    // timeChangeSummary luon null trong danh sach "Viec cua toi" - chi tinh toan
                    // (tranh N+1 query) cho man chi tiet 1 task (buildTaskResponse), xem Javadoc
                    // TimeChangeSummaryResponse.
                    return TaskResponse.from(task, categoryNameById.get(task.getCategoryId()),
                            imageUrlsByTaskId.getOrDefault(task.getId(), List.of()),
                            pendingCountByTaskId.getOrDefault(task.getId(), 0L).intValue(),
                            inquiringCountByTaskId.getOrDefault(task.getId(), 0L).intValue(),
                            budgetLockedTaskIds.contains(task.getId()),
                            suppliesLockedTaskIds.contains(task.getId()),
                            booking.map(BookingSummary::applicationId).orElse(null),
                            resolvePosterActionState(task, booking, pendingRescheduleByApplicationId),
                            resolveFinalAmount(booking),
                            resolveTaskerName(booking),
                            null,
                            countNewApplicants(applicationsByTaskId.getOrDefault(task.getId(), List.of()),
                                    lastReadAtByTaskId.get(task.getId())),
                            viewedTaskIds.contains(task.getId()),
                            pendingPriceProposalCountByTaskId.getOrDefault(task.getId(), 0),
                            booking.map(BookingSummary::heldAt).orElse(null),
                            booking.map(BookingSummary::releasedAt).orElse(null));
                })
                .toList();
    }

    /**
     * Xem chi tiet mot cong viec - dot nay chi chu task xem duoc (chua co man xem cong khai
     * cho Tasker, de dot UC10). Khong phai chu hoac khong ton tai deu nem cung
     * TSK-404-TASK_NOT_FOUND, khong phan biet 403/404 de tranh lo cong viec nao ton tai
     * thuoc ve tai khoan khac.
     */
    @Transactional(readOnly = true)
    public TaskResponse getTaskForOwner(UUID posterId, UUID taskId) {
        Task task = requireOwnedTask(posterId, taskId);
        return buildTaskResponse(task);
    }

    /**
     * Poster vua mo trang "Chi tiet cong viec" cua task nay (2026-10-10, yeu cau nguoi dung) - doi
     * moc posterHasViewed sang true vinh vien (khac markApplicantsViewed, khong "het moi" lai).
     * Upsert (tao dong dau tien neu chua co, xem Javadoc TaskPosterViewState).
     *
     * <p>TaskDetailPage.tsx (FE) goi fire-and-forget ngay luc mo trang, co the toi 2 lan gan nhu
     * cung luc (vd React StrictMode remount effect). Truoc day findBy...() roi saveAndFlush() +
     * catch DataIntegrityViolationException, nhung request thua van tra 500
     * UnexpectedRollbackException (2026-11-04): saveAndFlush() chay trong transaction con cua
     * repository nen khi no nem loi, transaction chung da bi danh dau rollback-only truoc khi
     * catch kip chay. Gio dung 1 cau INSERT ... ON DUPLICATE KEY UPDATE nguyen tu (xem
     * TaskPosterViewStateRepository.upsertViewedAt) nen khong con loi trung khoa nao de bat.
     */
    @Transactional
    public void markTaskViewedByPoster(UUID posterId, UUID taskId) {
        requireOwnedTask(posterId, taskId);
        posterViewStateRepository.upsertViewedAt(UUID.randomUUID(), taskId, posterId, clock.instant());
    }

    /**
     * Poster tu huy cong viec cua chinh minh (UC07) - tu do hoan toan khi con OPEN/PENDING_REVIEW,
     * khong phan biet co ung vien hay khong, khong phan biet PENDING/INQUIRING/INVITED. Tu
     * ASSIGNED tro di 409 CANNOT_CANCEL_ASSIGNED (huy phai qua UC14, dong thuan hai ben, ngoai
     * pham vi nay). Cascade dung nguyen dang TaskService.rejectFlaggedTask(): duyet toan bo don
     * cua task, don nao con "song" (ACTIVE_STATUSES_ON_TASK_CANCEL) chuyen CANCELLED, VA vo dieu
     * kien dong kenh chat neu co (closeChannelIfExists la no-op an toan cho don khong/da dong
     * kenh - khong can loc truoc theo status).
     */
    @Transactional
    public void cancelTask(UUID posterId, UUID taskId, CancelTaskRequest request) {
        Task task = requireOwnedTask(posterId, taskId);
        if (!POSTER_EDITABLE_STATUSES.contains(task.getStatus())) {
            throw new BusinessException(ErrorCode.CANNOT_CANCEL_ASSIGNED);
        }
        Instant now = clock.instant();
        task.cancelByPoster(request.cancelReason(), now);
        for (TaskApplication application : applicationRepository.findByTaskId(taskId)) {
            if (ACTIVE_STATUSES_ON_TASK_CANCEL.contains(application.getStatus())) {
                application.cancelBecauseTaskCancelled(now);
                // Bao Tasker cua don nay biet viec vua bi huy (UC17, xem ADR-005) - chi don con
                // "song" moi dang thuc su bi anh huong, khop dieu kien cancelBecauseTaskCancelled().
                eventPublisher.publishEvent(
                        new TaskCancelledEvent(application.getId(), taskId, application.getTaskerId()));
            }
            chatFacade.closeChannelIfExists(application.getId(), ChatSystemMessages.TASK_CANCELLED_BY_POSTER);
        }
    }

    /**
     * Poster sua mot cong viec da dang (UC07) - chi 6 truong trong UpdateTaskRequest, GHI DE
     * TOAN BO (null = xoa gia tri). title/description/anh/addressText/lat/lng/categoryId/
     * estimatedWorkersNeeded KHOA CUNG VINH VIEN, khong nam trong request nay nen khong bao gio
     * bi dong (giu nguyen rule UC07 goc).
     *
     * <p>Thu tu kiem tra: (1) task phai con OPEN/PENDING_REVIEW, khac 409 CANNOT_CANCEL_ASSIGNED
     * (huy/sua sau ASSIGNED di qua UC14/RESCHEDULE_PROPOSAL, khong qua duong nay); (2) tinh diff
     * THAT SU (so gia tri moi voi gia tri hien tai, KHONG dua vao viec field co mat trong request
     * hay khong - client luon gui du 6 truong ke ca truong dang bi disable tren form); (3) khoa
     * Tang 2 theo 2 muc (yeu cau nguoi dung 2026-09-30, vong 2): BROAD_LOCK_FIELDS (ngan sach) bi
     * khoa khi co BAT KY don nao thuoc ACTIVE_STATUSES_ON_TASK_CANCEL (tinh ca INQUIRING/INVITED -
     * ngan sach nhay cam hon, khoa som hon); FULL_LOCK_FIELDS (vat tu) CHI bi khoa khi co don
     * thuoc PENDING_LIKE_STATUSES (PENDING/TIME_CHANGED_NEEDS_RECONFIRM - INQUIRING/INVITED khong
     * khoa vat tu, van sua duoc). Ca 2 truy van SONG NGAY trong transaction nay, khong dung co luu
     * san. Field nao bi khoa (theo dung nhom cua no) VA co trong diff -> 409
     * FIELD_LOCKED_HAS_APPLICANTS kem danh sach field bi khoa trong details, KHONG luu gi ca (toan
     * bo request bi tu choi, ke ca cac truong khong bi khoa - dung y "tat ca hoac khong gi" de FE
     * xu ly don gian: submit lai sau khi da reset dung field bi khoa); (4) neu diff rong (khong
     * field nao thuc su doi) -> tra ve nguyen trang, KHONG tao su kien sua/khong doi status don
     * nao (double-submit vo hai); (5) ghi de Task, luu 1 TaskEditEvent + cac TaskEditChange tuong
     * ung diff; (6) duyet toan bo don cua task: don PENDING ma SCHEDULED_AT vua doi -> chuyen
     * TIME_CHANGED_NEEDS_RECONFIRM kem SYSTEM message rieng (Tier 3, doc lap voi khoa Tang 2 o
     * buoc 3 - SCHEDULED_AT khong thuoc BROAD_LOCK_FIELDS/FULL_LOCK_FIELDS); don INQUIRING/INVITED
     * ma SCHEDULED_AT hoac field FULL_LOCK_FIELDS (vat tu) vua doi that su -> SYSTEM message
     * "Poster vừa cập nhật..." kem ref_task_edit_id (budgetAmount KHONG bao gio roi vao nhanh nay
     * vi da bi BROAD_LOCK_FIELDS chan tu buoc 3 khi con INQUIRING/INVITED).
     */
    @Transactional
    public TaskResponse updateTask(UUID posterId, UUID taskId, UpdateTaskRequest request) {
        Task task = requireOwnedTask(posterId, taskId);
        if (!POSTER_EDITABLE_STATUSES.contains(task.getStatus())) {
            throw new BusinessException(ErrorCode.CANNOT_CANCEL_ASSIGNED,
                    "Công việc đã được giao, không thể tự sửa thông tin. Hãy trao đổi với Tasker trong hội thoại.");
        }

        List<TaskEditChangeDraft> diff = computeDiff(task, request);
        long activeApplicantCount = applicationRepository.countByTaskIdAndStatusIn(taskId, ACTIVE_STATUSES_ON_TASK_CANCEL);
        long pendingLikeCount = applicationRepository.countByTaskIdAndStatusIn(taskId, PENDING_LIKE_STATUSES);
        List<TaskEditableField> lockedFields = diff.stream().map(TaskEditChangeDraft::field)
                .filter(field -> (activeApplicantCount > 0 && BROAD_LOCK_FIELDS.contains(field))
                        || (pendingLikeCount > 0 && FULL_LOCK_FIELDS.contains(field)))
                .toList();
        if (!lockedFields.isEmpty()) {
            throw new BusinessException(ErrorCode.FIELD_LOCKED_HAS_APPLICANTS,
                    ErrorCode.FIELD_LOCKED_HAS_APPLICANTS.defaultMessage(),
                    Map.of("lockedFields", lockedFields.stream().map(Enum::name).toList()));
        }
        if (diff.isEmpty()) {
            return buildTaskResponse(task);
        }

        boolean scheduledAtChanged = diff.stream().anyMatch(c -> c.field() == TaskEditableField.SCHEDULED_AT);
        boolean suppliesChanged = diff.stream().anyMatch(c -> FULL_LOCK_FIELDS.contains(c.field()));

        Instant now = clock.instant();
        // Chi kiem tra khi gio hen THAT SU doi (2026-11-13): sua truong khac cua viec dang qua gio van duoc, nhung
        // doi sang gio moi thi gio moi phai cach hien tai it nhat task_min_lead_minutes (de Tasker kip xac nhan lai).
        if (scheduledAtChanged) {
            scheduleGuard.requireLeadTime(request.scheduledAt(), now);
        }
        task.updateEditableFields(request.locationType(), request.arrivalNotes(), request.suppliesStatus(),
                request.suppliesNote(), request.budgetAmount(), request.scheduledAt(), now);
        // Doi gio hen -> tinh lai nhan viec gap (2026-11-15). Chi bao Tasker khi viec CHUYEN tu khong-gap sang gap,
        // doi gio ma van gap thi khong bao lai (tranh lam phien); xa ra khoi khoang gap thi chi bo nhan.
        if (scheduledAtChanged) {
            boolean wasUrgent = task.isUrgent();
            boolean nowUrgent = urgencyPolicy.isUrgent(request.scheduledAt(), now);
            task.applyUrgency(nowUrgent);
            if (!wasUrgent && nowUrgent) {
                eventPublisher.publishEvent(new UrgentTaskPostedEvent(task.getId(), task.getPosterId(), task.getCategoryId()));
            }
        }

        TaskEditEvent event =editEventRepository.save(TaskEditEvent.of(UUID.randomUUID(), taskId, posterId, now));
        List<TaskEditChange> changeRows = new ArrayList<>();
        int sortOrder = 0;
        for (TaskEditChangeDraft change : diff) {
            changeRows.add(TaskEditChange.of(UUID.randomUUID(), event.getId(), change.field(), change.oldValue(),
                    change.newValue(), sortOrder++));
        }
        editChangeRepository.saveAll(changeRows);

        // Gio cu la null = Tasker ung tuyen luc gio con "thoa thuan"; Poster dang CHOT gio lan dau
        // (khong phai doi) - chi khac copy, van chung co che xac nhan lai.
        boolean timeWasNegotiable = diff.stream()
                .anyMatch(c -> c.field() == TaskEditableField.SCHEDULED_AT && c.oldValue() == null);

        if (scheduledAtChanged || suppliesChanged) {
            for (TaskApplication application : applicationRepository.findByTaskId(taskId)) {
                TaskApplicationStatus status = application.getStatus();
                if (scheduledAtChanged && status == TaskApplicationStatus.PENDING) {
                    application.markTimeChangedNeedsReconfirm(now);
                    chatFacade.postTaskEditSystemMessageIfOpen(application.getId(),
                            timeWasNegotiable
                                    ? ChatSystemMessages.TASK_TIME_SET_NEEDS_RECONFIRM
                                    : ChatSystemMessages.TASK_TIME_CHANGED_NEEDS_RECONFIRM,
                            event.getId(), ChatAudience.TASKER);
                    // Bao Tasker cua don nay biet can xac nhan lai (UC17) - 1 su kien cho MOI don
                    // PENDING bi anh huong, cung mau voi TaskCancelledEvent ben duoi.
                    eventPublisher.publishEvent(new TaskTimeChangedEvent(application.getId(), taskId,
                            application.getTaskerId(), timeWasNegotiable));
                } else if ((suppliesChanged || scheduledAtChanged)
                        && (status == TaskApplicationStatus.INQUIRING || status == TaskApplicationStatus.INVITED)) {
                    chatFacade.postTaskEditSystemMessageIfOpen(application.getId(),
                            ChatSystemMessages.TASK_UPDATED_BY_POSTER, event.getId(), ChatAudience.TASKER);
                }
            }
        }
        return buildTaskResponse(task);
    }

    /** Kiem tra task ton tai va thuoc ve dung Poster - gop 403/404 thanh TASK_NOT_FOUND. */
    private Task requireOwnedTask(UUID posterId, UUID taskId) {
        return taskRepository.findById(taskId)
                .filter(candidate -> candidate.getPosterId().equals(posterId))
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
    }

    /** Ghep TaskResponse tu 1 Task da co san trong transaction - dung sau createTask()/getTaskForOwner()/updateTask(). */
    private TaskResponse buildTaskResponse(Task task) {
        String categoryName = activeCategoryNameById().get(task.getCategoryId());
        List<String> imageUrls = imageRepository.findByTaskIdOrderByDisplayOrderAsc(task.getId()).stream()
                .map(TaskImage::getImageUrl).toList();
        int pendingApplicantCount = (int) applicationRepository.countByTaskIdAndStatus(task.getId(),
                TaskApplicationStatus.PENDING);
        int inquiringApplicantCount = (int) applicationRepository.countByTaskIdAndStatus(task.getId(),
                TaskApplicationStatus.INQUIRING);
        boolean budgetLocked = applicationRepository.countByTaskIdAndStatusIn(task.getId(),
                ACTIVE_STATUSES_ON_TASK_CANCEL) > 0;
        boolean suppliesLocked = applicationRepository.countByTaskIdAndStatusIn(task.getId(),
                PENDING_LIKE_STATUSES) > 0;
        Optional<BookingSummary> booking = resolveBooking(task);
        Instant lastReadAt = applicantReadStateRepository.findByTaskId(task.getId())
                .map(state -> state.getLastReadAt()).orElse(null);
        List<TaskApplication> applications = applicationRepository.findByTaskIdAndExternalInviteRefIsNull(task.getId());
        int newApplicantCount = countNewApplicants(applications, lastReadAt);
        int pendingPriceProposalCount = pendingPriceProposalCountByTaskId(applications)
                .getOrDefault(task.getId(), 0);
        boolean posterHasViewed = posterViewStateRepository
                .findByTaskIdAndAccountId(task.getId(), task.getPosterId()).isPresent();
        return TaskResponse.from(task, categoryName, imageUrls, pendingApplicantCount, inquiringApplicantCount,
                budgetLocked, suppliesLocked, booking.map(BookingSummary::applicationId).orElse(null),
                resolvePosterActionState(task, booking, pendingRescheduleProposalsFor(
                        task.getStatus() == TaskStatus.ASSIGNED
                                ? booking.map(b -> Set.of(b.applicationId())).orElse(Set.of())
                                : Set.of())),
                resolveFinalAmount(booking), resolveTaskerName(booking),
                resolveTimeChangeSummary(task), newApplicantCount, posterHasViewed, pendingPriceProposalCount,
                booking.map(BookingSummary::heldAt).orElse(null), booking.map(BookingSummary::releasedAt).orElse(null));
    }

    /**
     * Tom tat anh huong cua lan Poster doi SCHEDULED_AT gan nhat con hieu luc cho task nay
     * (2026-10-06, yeu cau nguoi dung - banner header khoi "Ung vien"). Tra ve null neu task
     * chua tung bi doi gio, HOAC khong con don nao dang TIME_CHANGED_NEEDS_RECONFIRM nua (da
     * giao viec/het hieu luc/ca 2 lan doi gio da duoc xu ly het) - dung yeu cau "chi hien sau khi
     * da co pending, chua co thi chua can hien". reconfirmedCount/withdrawnCount dem qua
     * task_application_events.ref_task_edit_event_id trung voi lan doi gio nay (xem
     * TaskApplicationService - noi cac event nay duoc ghi).
     */
    private TimeChangeSummaryResponse resolveTimeChangeSummary(Task task) {
        // Chi dem don con cho xac nhan GIO MOI: don cho vi Poster tu choi de xuat gia (cung trang thai
        // TIME_CHANGED_NEEDS_RECONFIRM, 2026-11-06) khong thuoc banner "doi gio" nay.
        int waitingCount = (int) applicationRepository.findByTaskId(task.getId()).stream()
                .filter(app -> app.getStatus() == TaskApplicationStatus.TIME_CHANGED_NEEDS_RECONFIRM
                        && reconfirmReasonResolver.resolve(app).timeChangePending())
                .count();
        if (waitingCount == 0) {
            return null;
        }
        List<TaskEditEvent> latest = editEventRepository
                .findWithScheduledAtChangeOrderByCreatedAtDesc(task.getId(), PageRequest.of(0, 1));
        if (latest.isEmpty()) {
            return null;
        }
        TaskEditEvent editEvent = latest.get(0);
        TaskEditChange scheduledAtChange = editChangeRepository.findByEventIdOrderBySortOrderAsc(editEvent.getId())
                .stream()
                .filter(change -> change.getField() == TaskEditableField.SCHEDULED_AT)
                .findFirst()
                .orElse(null);
        if (scheduledAtChange == null) {
            return null;
        }
        Instant fromScheduledAt = scheduledAtChange.getOldValue() != null
                ? Instant.parse(scheduledAtChange.getOldValue()) : null;
        Instant toScheduledAt = scheduledAtChange.getNewValue() != null
                ? Instant.parse(scheduledAtChange.getNewValue()) : null;
        List<TaskApplicationEvent> relatedEvents = applicationEventRepository
                .findByRefTaskEditEventId(editEvent.getId());
        int reconfirmedCount = (int) relatedEvents.stream()
                .filter(e -> e.getEventType() == TaskApplicationEventType.TIME_RECONFIRMED).count();
        int withdrawnCount = (int) relatedEvents.stream()
                .filter(e -> e.getEventType() == TaskApplicationEventType.WITHDRAWN).count();
        return new TimeChangeSummaryResponse(editEvent.getCreatedAt(), fromScheduledAt, toScheduledAt, waitingCount,
                reconfirmedCount, withdrawnCount);
    }

    /**
     * Booking that cua task (2026-10-02) - CHI goi BookingFacade khi task dang ASSIGNED hoac
     * COMPLETED (truong hop OPEN pho bien hon nhieu khong co booking nao, tranh goi thua). Rong
     * neu task con OPEN/chua tung duoc giao, hoac (khong nen xay ra) ASSIGNED/COMPLETED ma chua
     * co booking. Dung chung lam nguon cho ca winningApplicationId va needsPosterAction
     * (2026-10-06) de khong goi BookingFacade 2 lan cho cung 1 task.
     *
     * <p>Addendum 2026-10-07 (bugfix): truoc day chi gom ASSIGNED, nen ngay sau khi Poster "Xac
     * nhan hoan tat" (Task chuyen COMPLETED, xem TaskFacade.completeTask()) va trang goi lai
     * onRefresh(), TaskResponse.winningApplicationId roi ve null giua chung - lam nut "Gui danh
     * gia" o PostAssignmentFlow.tsx (can winningApplicationId de goi submitReview()) im lang
     * khong lam gi (handleSubmitReview() co guard "if (!winningApplicationId) return", khong
     * nem loi, khong goi API - rat kho phat hien tu phia FE). Them COMPLETED vao day de
     * winningApplicationId song sot qua moc "Xac nhan hoan tat", dung cho ca buoc danh gia sau do.
     *
     * <p>Addendum 2026-10-14 (bugfix, cung lop loi voi addendum tren): tu luc ReviewFacadeImpl.
     * submit() goi closeTaskAfterReviews() -> Task.close() khi CA HAI ben vua cong khai danh gia
     * (xem docs/PROGRESS-REVIEW-MODULE.md), Task co the dat CLOSED trong khi Poster van con dang
     * o man hinh danh gia (vd mot minh Poster da gui, dang cho Tasker gui not). Thieu CLOSED o
     * day lam winningApplicationId roi ve null ngay khi Tasker gui xong (Task chuyen CLOSED) va
     * Poster tai lai trang - PostAssignmentFlow.tsx khong con winningApplicationId de goi
     * getReviews(), nen hien lai y nguyen form "chua danh gia" du Poster da gui tu truoc, va nut
     * "Gui danh gia" cung im lang khong lam gi vi cung guard neu tren. Them CLOSED de
     * winningApplicationId song sot qua ca moc dong Task sau danh gia.
     */
    private Optional<BookingSummary> resolveBooking(Task task) {
        if (task.getStatus() != TaskStatus.ASSIGNED && task.getStatus() != TaskStatus.COMPLETED
                && task.getStatus() != TaskStatus.CLOSED) {
            return Optional.empty();
        }
        return bookingFacade.findByTaskId(task.getId());
    }

    /** Goi ChatFacade 1 lan cho 1 tap application (rong thi khong goi) - xem ChatFacade.findPendingRescheduleProposals. */
    private Map<UUID, PendingRescheduleProposal> pendingRescheduleProposalsFor(Set<UUID> applicationIds) {
        return applicationIds.isEmpty() ? Map.of() : chatFacade.findPendingRescheduleProposals(applicationIds);
    }

    /**
     * Cac viec dang cho Poster xu ly o task nay (2026-10-06 tab "Can ban xu ly" gom ca viec da
     * giao; 2026-10-27 tach tung ly do cu the de the viec noi ro cho gi, khong noi chung): (1) Tasker
     * da bao xong - Booking dang AWAITING_CONFIRMATION, cho Poster nghiem thu; (2) co batch chi phi
     * phat sinh dang PENDING cho application thang cuoc - tra tong tien cac batch do; (3) co de xuat
     * doi lich do TASKER tao ma Poster chua tra loi (de xuat do chinh Poster tao thi KHONG tinh -
     * luc do la Tasker phai tra loi). Tin nhan chat thuong khong tinh. NONE neu chua co booking
     * (chua ASSIGNED, xem resolveBooking).
     */
    private TaskResponse.PosterActionState resolvePosterActionState(Task task, Optional<BookingSummary> booking,
            Map<UUID, PendingRescheduleProposal> pendingRescheduleByApplicationId) {
        return booking.map(b -> {
            List<TaskExtraCostBatch> pendingBatches = extraCostBatchRepository
                    .findByApplicationIdAndStatus(b.applicationId(), ExtraCostBatchStatus.PENDING);
            Long pendingExtraCostTotal = pendingBatches.isEmpty() ? null
                    : pendingBatches.stream().mapToLong(TaskExtraCostBatch::getTotalAmount).sum();
            PendingRescheduleProposal reschedule = pendingRescheduleByApplicationId.get(b.applicationId());
            Instant rescheduleFromTasker = reschedule != null && !task.getPosterId().equals(reschedule.proposerAccountId())
                    ? reschedule.proposedTime() : null;
            return new TaskResponse.PosterActionState(b.status() == BookingStatus.AWAITING_CONFIRMATION,
                    pendingExtraCostTotal, rescheduleFromTasker);
        }).orElse(TaskResponse.PosterActionState.NONE);
    }

    /**
     * "Chi phi da chot" hien o the/trang chi tiet cong viec cho Poster tu khi ASSIGNED (yeu cau
     * nguoi dung 2026-10-06, thay cho "Ngan sach ban dau"/"Thoa thuan") - feeBaseAmount (gia chot
     * luc "Chon nguoi nay") cong don toan bo batch chi phi phat sinh da duyet, dung cong thuc
     * requiredTotal cua ExtraCostMoneySummaryResponse (xem TaskExtraCostService.buildSummary) ma
     * khong can goi lai escrow/heldAmount o day. null neu task chua co booking (chua ASSIGNED,
     * xem resolveBooking).
     */
    private Long resolveFinalAmount(Optional<BookingSummary> booking) {
        return booking.map(b -> {
            long approvedExtraTotal = extraCostBatchRepository
                    .findByApplicationIdAndStatus(b.applicationId(), ExtraCostBatchStatus.APPROVED).stream()
                    .mapToLong(TaskExtraCostBatch::getTotalAmount)
                    .sum();
            return b.feeBaseAmount() + approvedExtraTotal;
        }).orElse(null);
    }

    /**
     * Ten hien thi cua Tasker da duoc chon o UC11 cho task nay (2026-10-06, yeu cau nguoi dung) -
     * dung o the "Viec cua toi" ben Poster de hien "ai da nhan viec" thay cho so luong ung vien
     * khi task da ASSIGNED. null neu task chua co booking (chua ASSIGNED, xem resolveBooking)
     * hoac Tasker chua tung tao ho so (lazy-create, xem UserFacade.findProfile).
     */
    private String resolveTaskerName(Optional<BookingSummary> booking) {
        return booking.flatMap(b -> userFacade.findProfile(b.taskerId()))
                .map(UserProfileSummary::fullName)
                .orElse(null);
    }

    /**
     * So gia tri hien tai cua Task voi gia tri moi trong UpdateTaskRequest cho toan bo 6 truong
     * sua duoc - CHI field nao THAT SU doi gia tri (sau khi chuoi rong da quy ve null) moi co mat
     * trong danh sach tra ve, dung thu tu khai bao TaskEditableField. Day la co so DUY NHAT de
     * quyet dinh field nao bi khoa (Tang 2 + dang co PENDING) va field nao can luu lai lich su -
     * KHONG dua vao viec request co gui field do hay khong (client luon gui du 6 truong).
     */
    private List<TaskEditChangeDraft> computeDiff(Task task, UpdateTaskRequest request) {
        List<TaskEditChangeDraft> diff = new ArrayList<>();
        addIfChanged(diff, TaskEditableField.LOCATION_TYPE, enumToRaw(task.getLocationType()),
                enumToRaw(request.locationType()));
        addIfChanged(diff, TaskEditableField.ARRIVAL_NOTES, blankToNull(task.getArrivalNotes()),
                blankToNull(request.arrivalNotes()));
        addIfChanged(diff, TaskEditableField.BUDGET_AMOUNT, longToRaw(task.getBudgetAmount()),
                longToRaw(request.budgetAmount()));
        addIfChanged(diff, TaskEditableField.SUPPLIES_STATUS, enumToRaw(task.getSuppliesStatus()),
                enumToRaw(request.suppliesStatus()));
        addIfChanged(diff, TaskEditableField.SUPPLIES_NOTE, blankToNull(task.getSuppliesNote()),
                blankToNull(request.suppliesNote()));
        addIfChanged(diff, TaskEditableField.SCHEDULED_AT, instantToRaw(task.getScheduledAt()),
                instantToRaw(request.scheduledAt()));
        return diff;
    }

    private static void addIfChanged(List<TaskEditChangeDraft> diff, TaskEditableField field, String oldValue,
            String newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            diff.add(new TaskEditChangeDraft(field, oldValue, newValue));
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String enumToRaw(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static String longToRaw(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String instantToRaw(Instant value) {
        return value == null ? null : value.toString();
    }

    /** 1 field da doi gia tri, tinh truoc khi ghi de Task - gia tri THO, dung de quyet dinh khoa va luu TaskEditChange. */
    private record TaskEditChangeDraft(TaskEditableField field, String oldValue, String newValue) {
    }

    /**
     * Chi Admin: hang doi cong viec dang can hau kiem (needs_admin_review = true, xem
     * .claude/rules/15-ai-module.md), moi nhat truoc, loc duoc theo ly do gan co. reasonFilter
     * null nghia la lay tat ca ly do.
     */
    @Transactional(readOnly = true)
    public Page<TaskReviewSummaryResponse> listFlaggedTasks(TaskAiFlagReason reasonFilter, Pageable pageable) {
        Page<Task> page = reasonFilter == null
                ? taskRepository.findByNeedsAdminReviewTrueOrderByCreatedAtDesc(pageable)
                : taskRepository.findByNeedsAdminReviewTrueAndAiFlagReasonOrderByCreatedAtDesc(reasonFilter, pageable);
        Map<UUID, String> categoryNameById = activeCategoryNameById();
        Map<UUID, List<String>> imageUrlsByTaskId = imageRepository
                .findByTaskIdInOrderByDisplayOrderAsc(page.map(Task::getId).toList()).stream()
                .collect(Collectors.groupingBy(TaskImage::getTaskId,
                        Collectors.mapping(TaskImage::getImageUrl, Collectors.toList())));
        return page.map(task -> TaskReviewSummaryResponse.from(task, categoryNameById.get(task.getCategoryId()),
                imageUrlsByTaskId.getOrDefault(task.getId(), List.of())));
    }

    /**
     * Chi Admin: xac nhan mot cong viec dang hau kiem la KHONG vi pham - go co, giu nguyen
     * status hien tai (task van OPEN tu luc dang, khong doi gi ngoai co hau kiem).
     */
    @Transactional
    public void resolveFlaggedTask(UUID taskId, UUID adminAccountId) {
        Task task = requireFlaggedTask(taskId);
        task.resolveReview(adminAccountId, clock.instant());
    }

    /**
     * Chi Admin: tu choi mot cong viec dang hau kiem, bat buoc kem ly do - chuyen status sang
     * REJECTED (nhanh thoat da co san trong state machine, xem .claude/rules/01-domain-glossary.md),
     * an khoi feed Tasker ngay (feed chi loc status OPEN). Chi cho phep khi con OPEN - da
     * ASSIGNED (co Tasker nhan) thi khong cho tu choi nua qua duong nay, tranh pha vo booking
     * dang co (ngoai pham vi xu ly cua tinh nang hau kiem nay). Vi task con OPEN nen cac don
     * ung tuyen (neu co) chi co the dang PENDING/INQUIRING/INVITED - dong TAT CA kenh chat con
     * OPEN cua cac don nay kem 1 SYSTEM message bao ly do (theo yeu cau nguoi dung: Poster/Tasker
     * khong duoc tiep tuc nhan tin cho 1 cong viec da bi Admin tu choi). closeChannelIfExists()
     * la no-op an toan cho don nao chua tung co kenh hoac kenh da CLOSED tu truoc, nen khong can
     * loc truoc theo status - duyet thang toan bo don cua task.
     */
    @Transactional
    public void rejectFlaggedTask(UUID taskId, UUID adminAccountId, RejectTaskRequest request) {
        Task task = requireFlaggedTask(taskId);
        if (task.getStatus() != TaskStatus.OPEN) {
            throw new BusinessException(ErrorCode.TASK_NOT_OPEN_FOR_REJECTION);
        }
        task.rejectByAdmin(adminAccountId, request.rejectionReason(), clock.instant());
        // Bao Poster chu task biet (UC17, xem ADR-005).
        eventPublisher.publishEvent(new TaskRejectedByAdminEvent(taskId, task.getPosterId()));
        for (TaskApplication application : applicationRepository.findByTaskId(taskId)) {
            chatFacade.closeChannelIfExists(application.getId(), ChatSystemMessages.TASK_REJECTED_BY_ADMIN);
            // Don con "song" (ACTIVE_STATUSES_ON_TASK_CANCEL) moi thuc su bi anh huong - bao
            // tung Tasker do biet (task luc nay con OPEN nen co the da co ung vien, xem Javadoc
            // method nay).
            if (ACTIVE_STATUSES_ON_TASK_CANCEL.contains(application.getStatus())) {
                eventPublisher.publishEvent(new TaskApplicationRejectedByAdminEvent(application.getId(), taskId,
                        application.getTaskerId()));
            }
        }
    }

    /** Tim cong viec dang can hau kiem theo id - nem TASK_NOT_FOUND neu khong ton tai, TASK_NOT_FLAGGED_FOR_REVIEW neu co da duoc xu ly truoc do. */
    private Task requireFlaggedTask(UUID taskId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
        if (!task.isNeedsAdminReview()) {
            throw new BusinessException(ErrorCode.TASK_NOT_FLAGGED_FOR_REVIEW);
        }
        return task;
    }

    /**
     * Chuc nang kiem duyet luc submit (xem .claude/rules/15-ai-module.md): goi AI phan loai
     * tren mo ta CUOI CUNG Poster da chot, roi gan co hau kiem vao task neu can. Poster tu
     * chon danh muc hoan toan tu do - KHONG con so sanh voi danh muc AI de xuat (bo nhom
     * POSTER_OVERRIDE), AI chi con phat hien OTHER (ngoai 5 nhom dich vu) va SUSPICIOUS.
     */
    private void classifyAndFlag(Task task, String description, List<ServiceCategorySummary> categories) {
        Optional<CategoryClassificationResult> result = aiFacade.classifyTaskCategory(
                new CategoryClassificationRequest(description, toCandidates(categories), SUSPICIOUS_CRITERIA));

        if (result.isEmpty()) {
            task.applyAiClassification(true, TaskAiFlagReason.CLASSIFICATION_FAILED);
            return;
        }
        CategoryClassificationResult classification = result.get();
        switch (classification.outcome()) {
            case SUSPICIOUS -> task.applyAiClassification(true,
                    SUSPICIOUS_REASON_BY_CODE.getOrDefault(classification.suspiciousReason(),
                            TaskAiFlagReason.SUSPICIOUS_UNSAFE));
            case OTHER -> task.applyAiClassification(true, TaskAiFlagReason.OTHER_CATEGORY);
            case CATEGORY -> task.applyAiClassification(false, null);
        }
    }

    /** Ghep danh sach danh muc active thanh ung vien cho AI - contextText la kho tri thuc RAG (description+keywords). */
    private List<CategoryClassificationRequest.CandidateCategory> toCandidates(List<ServiceCategorySummary> categories) {
        return categories.stream()
                .map(category -> new CategoryClassificationRequest.CandidateCategory(category.code(),
                        category.name(), buildContextText(category)))
                .toList();
    }

    /** Ghep description + keywords cua mot danh muc thanh mot doan ngu canh cho AI, khong de null lot vao chuoi. */
    private String buildContextText(ServiceCategorySummary category) {
        String description = category.description() == null ? "" : category.description();
        String keywords = category.keywords() == null ? "" : category.keywords();
        return (description + " " + keywords).trim();
    }

    /** Tra ten danh muc theo id, dung de enrich TaskResponse ma khong tu JOIN bang cua module User. */
    private Map<UUID, String> activeCategoryNameById() {
        return userFacade.listActiveServiceCategories().stream()
                .collect(Collectors.toMap(ServiceCategorySummary::id, ServiceCategorySummary::name));
    }

    /** Luu danh sach anh minh hoa theo dung thu tu nguoi dung da chon (displayOrder = vi tri trong danh sach). */
    private List<TaskImage> saveImages(UUID taskId, List<String> imageUrls) {
        List<TaskImage> images = new ArrayList<>();
        for (int i = 0; i < imageUrls.size(); i++) {
            images.add(new TaskImage(UUID.randomUUID(), taskId, imageUrls.get(i), i));
        }
        return imageRepository.saveAll(images);
    }
}
