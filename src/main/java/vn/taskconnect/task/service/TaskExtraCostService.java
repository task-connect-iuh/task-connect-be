package vn.taskconnect.task.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingEscrowSummary;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.ExtraCostBatchStatus;
import vn.taskconnect.task.api.ExtraCostWithdrawReason;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.event.ExtraCostApprovedEvent;
import vn.taskconnect.task.api.event.ExtraCostRejectedEvent;
import vn.taskconnect.task.api.event.ExtraCostSubmittedEvent;
import vn.taskconnect.task.dto.request.ConfirmExtraCostPriceRequest;
import vn.taskconnect.task.dto.request.ConfirmExtraCostPriceRequest.ConfirmedItemPrice;
import vn.taskconnect.task.dto.request.ExtraCostItemInput;
import vn.taskconnect.task.dto.response.ExtraCostBatchResponse;
import vn.taskconnect.task.dto.response.ExtraCostItemResponse;
import vn.taskconnect.task.dto.response.ExtraCostMoneySummaryResponse;
import vn.taskconnect.task.entity.Task;
import vn.taskconnect.task.entity.TaskApplication;
import vn.taskconnect.task.entity.TaskExtraCostBatch;
import vn.taskconnect.task.entity.TaskExtraCostItem;
import vn.taskconnect.task.infrastructure.TaskExtraCostRealtimePublisher;
import vn.taskconnect.task.repository.TaskApplicationRepository;
import vn.taskconnect.task.repository.TaskExtraCostBatchRepository;
import vn.taskconnect.task.repository.TaskExtraCostItemRepository;
import vn.taskconnect.task.repository.TaskRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Nghiep vu "Chi phi phat sinh" (quyet dinh nguoi dung 2026-10-02) - Tasker da ung tien mua vat
 * tu/cong lam phat sinh, dang len lam bang chung minh bach de Poster tra lai sau khi hoan thanh.
 * Day la co che RIENG, KHONG tai su dung task_price_history/ChangeType (xem Javadoc
 * TaskPriceNegotiationService): price_history chi luu 1 so tien THAY THE (renegotiate gia chot),
 * con o day la danh sach nhieu khoan DOC LAP cong don vao so tien Poster phai tra THEM, moi khoan
 * co ten/anh rieng, gom thanh tung "batch" (xem TaskExtraCostBatch/TaskExtraCostItem).
 *
 * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW (luong "tra tien mat") TU DAY
 * CUNG dung duoc tinh nang nay (truoc do bi chan hoan toan qua requireFullEscrow() o submit()) -
 * khac biet DUY NHAT voi FULL_ESCROW: khong can buoc "Nap" (topUp() VAN CHI danh cho FULL_ESCROW,
 * xem requireFullEscrow() ben duoi) - batch CONFIRMED cho booking tien mat coi nhu da "tra" ngay
 * (cong thang vao tong tien mat Poster dua cho Tasker luc nghiem thu, xem buildSummary()
 * deltaNeeded luon = 0 cho payment method nay). Phi nen tang luc Poster "Xac nhan hoan tat"
 * (BookingFacadeImpl.confirmCompletion()) tinh lai TREN CA phan phat sinh da confirm (xem
 * getConfirmedExtraTotal(), goi tu TaskApplicationService.confirmBookingCompletion()), khong chi
 * tren feeBaseAmount ban dau.
 *
 * <p>Doi mo hinh "khoang gia + xac nhan" (yeu cau nguoi dung 2026-10-29, kieu Instacart/Grab mua
 * ho) - giai quyet mismatch giua gia Tasker de xuat luc dang va gia thuc te luc mua: Tasker dang
 * KHOANG GIA (min/max), Poster approve() KHOANG GIA do (CHUA mat tien, CHUA cong vao requiredTotal),
 * Tasker di mua roi goi confirmPrice() voi gia THUC TE + hoa don trong vong 6 gio - chi khi do
 * batch moi CONFIRMED va duoc cong vao requiredTotal. Neu gia thuc te lech khoang da duyet, Tasker
 * co the withdraw() (bat buoc chon ly do) roi dang lai batch moi voi khoang gia khac. Qua 6 gio
 * chua confirmPrice() thi batch tu EXPIRED - xu ly LAZY (khong them scheduled job moi, nhat quan
 * voi quyet dinh nguoi dung 2026-10-14 ve het han top-up, xem expireStaleBatches()).
 */
@Service
public class TaskExtraCostService {

    private final TaskApplicationRepository applicationRepository;
    private final TaskRepository taskRepository;
    private final TaskExtraCostBatchRepository batchRepository;
    private final TaskExtraCostItemRepository itemRepository;
    private final BookingFacade bookingFacade;
    private final ChatFacade chatFacade;
    private final UserFacade userFacade;
    private final Clock clock;
    private final TaskExtraCostRealtimePublisher realtimePublisher;
    private final ApplicationEventPublisher eventPublisher;

    public TaskExtraCostService(TaskApplicationRepository applicationRepository, TaskRepository taskRepository,
            TaskExtraCostBatchRepository batchRepository, TaskExtraCostItemRepository itemRepository,
            BookingFacade bookingFacade, ChatFacade chatFacade, UserFacade userFacade, Clock clock,
            TaskExtraCostRealtimePublisher realtimePublisher, ApplicationEventPublisher eventPublisher) {
        this.applicationRepository = applicationRepository;
        this.taskRepository = taskRepository;
        this.batchRepository = batchRepository;
        this.itemRepository = itemRepository;
        this.bookingFacade = bookingFacade;
        this.chatFacade = chatFacade;
        this.userFacade = userFacade;
        this.clock = clock;
        this.realtimePublisher = realtimePublisher;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Tasker dang 1 batch moi (co the gom nhieu khoan, moi khoan la 1 KHOANG GIA min/max). Gate:
     * application phai thuoc ve chinh taskerId nay, task phai dang ASSIGNED, va khong duoc co
     * batch nao khac dang PENDING cho cung application. Tu 2026-10-15 (quyet dinh nguoi dung)
     * KHONG con gate requireFullEscrow() o day nua - FEE_ONLY_ESCROW cung dung duoc tinh nang nay
     * (xem Javadoc class). totalMinAmount/totalMaxAmount cache luc dang (= tong min/max tung
     * item), khong tinh lai sau do. Dang xong gui 1 tin nhan EXTRA_COST_BATCH vao chat (the rieng,
     * giong PRICE_PROPOSAL - bo sung 2026-10-03), KHONG con dong SYSTEM text rieng nhu truoc.
     */
    @Transactional
    public ExtraCostMoneySummaryResponse submit(UUID taskerId, UUID applicationId, String note,
            List<ExtraCostItemInput> items) {
        TaskApplication application = requireOwnTaskerApplication(taskerId, applicationId);
        Task task = requireTask(application.getTaskId());
        requireAssigned(task);
        if (batchRepository.existsByApplicationIdAndStatus(applicationId, ExtraCostBatchStatus.PENDING)) {
            throw new BusinessException(ErrorCode.EXTRA_COST_BATCH_PENDING);
        }

        long totalMinAmount = items.stream().mapToLong(ExtraCostItemInput::minAmount).sum();
        long totalMaxAmount = items.stream().mapToLong(ExtraCostItemInput::maxAmount).sum();
        int batchNo = batchRepository.countByApplicationId(applicationId) + 1;
        Instant now = clock.instant();
        TaskExtraCostBatch batch = TaskExtraCostBatch.submit(UUID.randomUUID(), batchNo, applicationId,
                totalMinAmount, totalMaxAmount, note, taskerId, now);
        batchRepository.save(batch);
        itemRepository.saveAll(toItemEntities(batch.getId(), items, now));

        chatFacade.postExtraCostBatchMessageIfOpen(applicationId, taskerId, batch.getId());
        // Bao Poster co batch moi can duyet qua chuong thong bao (2026-10-28).
        eventPublisher.publishEvent(
                new ExtraCostSubmittedEvent(applicationId, task.getId(), task.getPosterId(), taskerId,
                        totalMaxAmount));
        return publishAndReturn(applicationId);
    }

    /**
     * Tasker tu thu hoi batch do chinh minh dang. Cho phep khi dang PENDING (reasonCode tuy chon,
     * giu hanh vi cu) HOAC dang APPROVED (gia thuc te lech khoang da duyet - reasonCode BAT BUOC,
     * neu OTHER thi reasonNote cung bat buoc - yeu cau nguoi dung 2026-10-29).
     */
    @Transactional
    public ExtraCostMoneySummaryResponse withdraw(UUID taskerId, UUID applicationId, UUID batchId,
            ExtraCostWithdrawReason reasonCode, String reasonNote) {
        requireOwnTaskerApplication(taskerId, applicationId);
        TaskExtraCostBatch batch = requireWithdrawableBatch(applicationId, batchId);
        boolean wasApproved = batch.getStatus() == ExtraCostBatchStatus.APPROVED;
        if (wasApproved) {
            if (reasonCode == null) {
                throw new BusinessException(ErrorCode.EXTRA_COST_WITHDRAW_REASON_REQUIRED);
            }
            if (reasonCode == ExtraCostWithdrawReason.OTHER && (reasonNote == null || reasonNote.isBlank())) {
                throw new BusinessException(ErrorCode.EXTRA_COST_WITHDRAW_REASON_NOTE_REQUIRED);
            }
        }
        batch.withdraw(reasonCode, reasonNote, clock.instant());
        if (wasApproved) {
            chatFacade.postSystemMessageIfOpen(applicationId, ChatSystemMessages
                    .extraCostWithdrawnAfterApproval(resolveDisplayName(taskerId), describeReason(reasonCode)));
        } else {
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.extraCostWithdrawn(resolveDisplayName(taskerId)));
        }
        return publishAndReturn(applicationId);
    }

    /** Poster dong y KHOANG GIA batch dang PENDING - chua mat tien, chi mo "cua so" 6h de Tasker di mua + confirmPrice() (xem Javadoc class, TaskExtraCostBatch.approve()). */
    @Transactional
    public ExtraCostMoneySummaryResponse approve(UUID posterId, UUID applicationId, UUID batchId) {
        TaskApplication application = requireOwnPosterApplication(posterId, applicationId);
        TaskExtraCostBatch batch = requirePendingBatch(applicationId, batchId);
        batch.approve(posterId, clock.instant());
        chatFacade.postSystemMessageIfOpen(applicationId, ChatSystemMessages
                .extraCostApproved(resolveDisplayName(posterId), batch.getTotalMinAmount(), batch.getTotalMaxAmount()));
        // Bao Tasker da dang batch nay biet vua duoc duyet (UC17, xem ADR-005).
        eventPublisher.publishEvent(new ExtraCostApprovedEvent(applicationId, application.getTaskId(),
                application.getTaskerId(), batch.getTotalMinAmount(), batch.getTotalMaxAmount()));
        return publishAndReturn(applicationId);
    }

    /** Poster tu choi batch dang PENDING. */
    @Transactional
    public ExtraCostMoneySummaryResponse reject(UUID posterId, UUID applicationId, UUID batchId) {
        TaskApplication application = requireOwnPosterApplication(posterId, applicationId);
        TaskExtraCostBatch batch = requirePendingBatch(applicationId, batchId);
        batch.reject(posterId, clock.instant());
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.extraCostRejected(resolveDisplayName(posterId)));
        // Bao Tasker da gui batch biet bi tu choi qua chuong thong bao (2026-10-28).
        eventPublisher.publishEvent(new ExtraCostRejectedEvent(applicationId, application.getTaskId(), posterId,
                application.getTaskerId(), batch.getTotalMaxAmount()));
        return publishAndReturn(applicationId);
    }

    /**
     * Tasker xac nhan gia THUC TE sau khi da di mua, kem anh hoa don cho tung khoan - batch phai
     * dang APPROVED va CHUA qua confirmDeadlineAt (qua han thi lazy-EXPIRED ngay tai day, throw
     * EXTRA_COST_CONFIRM_DEADLINE_PASSED, khong cho confirm nua). Phai gui du so item cua batch,
     * moi actualAmount phai nam trong [minAmount, maxAmount] da duyet - sai 1 trong 2 dieu kien
     * nay thi toan bo request bi reject (khong confirm mot phan), Tasker dung withdraw() + dang
     * lai batch moi neu gia thuc te lech khoang.
     */
    @Transactional
    public ExtraCostMoneySummaryResponse confirmPrice(UUID taskerId, UUID applicationId, UUID batchId,
            ConfirmExtraCostPriceRequest request) {
        requireOwnTaskerApplication(taskerId, applicationId);
        TaskExtraCostBatch batch = batchRepository.findByIdAndApplicationId(batchId, applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXTRA_COST_BATCH_NOT_FOUND));
        Instant now = clock.instant();
        if (batch.getStatus() == ExtraCostBatchStatus.APPROVED && batch.getConfirmDeadlineAt() != null
                && now.isAfter(batch.getConfirmDeadlineAt())) {
            batch.expire(now);
            throw new BusinessException(ErrorCode.EXTRA_COST_CONFIRM_DEADLINE_PASSED);
        }
        if (batch.getStatus() != ExtraCostBatchStatus.APPROVED) {
            throw new BusinessException(ErrorCode.EXTRA_COST_BATCH_NOT_APPROVED);
        }

        List<TaskExtraCostItem> items = itemRepository.findByBatchIdOrderBySortOrderAsc(batchId);
        if (items.size() != request.items().size()) {
            throw new BusinessException(ErrorCode.EXTRA_COST_ITEM_COUNT_MISMATCH);
        }
        Map<UUID, ConfirmedItemPrice> pricesByItemId = request.items().stream()
                .collect(Collectors.toMap(ConfirmedItemPrice::itemId, price -> price));

        long total = 0;
        for (TaskExtraCostItem item : items) {
            ConfirmedItemPrice price = pricesByItemId.get(item.getId());
            if (price == null) {
                throw new BusinessException(ErrorCode.EXTRA_COST_ITEM_NOT_FOUND);
            }
            if (price.actualAmount() < item.getMinAmount() || price.actualAmount() > item.getMaxAmount()) {
                throw new BusinessException(ErrorCode.EXTRA_COST_ACTUAL_AMOUNT_OUT_OF_RANGE);
            }
            total += price.actualAmount();
        }
        for (TaskExtraCostItem item : items) {
            ConfirmedItemPrice price = pricesByItemId.get(item.getId());
            item.confirmActualPrice(price.actualAmount(), price.receiptPhotoUrl());
        }
        itemRepository.saveAll(items);
        batch.confirmPrice(total, now);
        chatFacade.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.extraCostConfirmed(resolveDisplayName(taskerId), total));
        return publishAndReturn(applicationId);
    }

    /**
     * Poster bam "Nap" - tao 1 phien thanh toan PayOS cho dung phan con thieu de dat requiredTotal
     * hien tai (chi phi chot ban dau + tong cac batch da CONFIRMED), roi goi PayOS lay checkoutUrl
     * ngay. KHONG @Transactional (khac phien ban gia lap cu) - 2 loi goi BookingFacade RIENG,
     * KHONG chung 1 transaction (buoc 2 goi PayOS, cam mo transaction DB trong luc goi API ben
     * ngoai, cung ly do voi TaskApplicationController.confirm()/BookingFacade.requestEscrowCheckoutLink()).
     * Khong lam gi (khong tao phien moi) neu da du, xem PaymentFacadeImpl.topUpToTarget. CHI dung
     * duoc voi FULL_ESCROW (xem requireFullEscrow(), chuyen gate ve day tu 2026-10-15) - booking
     * tien mat (FEE_ONLY_ESCROW) khong bao gio can "Nap" vi khong co gi giu qua PayOS ca,
     * buildSummary() da tra deltaNeeded = 0 ngay tu dau nen FE khong hien nut nay cho payment
     * method do, nhung van gate lai o day phong truong hop goi thang API.
     */
    public ExtraCostMoneySummaryResponse topUp(UUID posterId, UUID applicationId) {
        requireOwnPosterApplication(posterId, applicationId);
        requireFullEscrow(applicationId);
        ExtraCostMoneySummaryResponse current = buildSummary(applicationId);
        bookingFacade.topUpEscrow(applicationId, current.requiredTotal());
        bookingFacade.requestTopupCheckoutLink(applicationId);
        return publishAndReturn(applicationId);
    }

    /**
     * Dung chung cho MOI hanh dong doi tien (submit/withdraw/approve/reject/confirmPrice/topUp) -
     * build lai summary MOI NHAT roi publish qua WebSocket (2026-10-14, yeu cau nguoi dung) de ben
     * KHONG hanh dong (Poster khi Tasker vua dang/thu hoi/confirm, Tasker khi Poster vua
     * duyet/tu choi/nap) thay ngay tren PostAssignmentFlow.tsx lan khung chat InboxPage.tsx, khong
     * can tai lai trang - xem Javadoc TaskExtraCostRealtimePublisher.
     */
    private ExtraCostMoneySummaryResponse publishAndReturn(UUID applicationId) {
        ExtraCostMoneySummaryResponse summary = buildSummary(applicationId);
        realtimePublisher.publishSummaryChange(applicationId, summary);
        return summary;
    }

    /**
     * Xem tong hop tien cua 1 application - ca Poster va Tasker cua don do xem duoc. KHONG con
     * readOnly (tu 2026-10-14) - buildSummary() co the ghi (revert lazy batch EXPIRED khi phat
     * hien phien "Nap" lien quan da het han, hoac khi qua han confirm 6h, xem Javadoc
     * buildSummary()); danh dau readOnly=true se khien Hibernate bo qua moi ghi (cung loai bug da
     * gap va sua o BookingFacadeImpl.requestEscrowCheckoutLink(), xem docs/PROGRESS-PAYMENT-MODULE.md).
     */
    @Transactional
    public ExtraCostMoneySummaryResponse getSummary(UUID viewerId, UUID applicationId) {
        requireParty(viewerId, applicationId);
        return buildSummary(applicationId);
    }

    /** Application phai ton tai va thuoc ve dung taskerId nay - gop 403/404 thanh APPLICATION_NOT_FOUND, tranh lo du lieu. */
    private TaskApplication requireOwnTaskerApplication(UUID taskerId, UUID applicationId) {
        return applicationRepository.findById(applicationId)
                .filter(application -> application.getTaskerId().equals(taskerId))
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
    }

    /** Application phai ton tai va task cha phai thuoc ve dung posterId nay - gop 403/404 thanh APPLICATION_NOT_FOUND. */
    private TaskApplication requireOwnPosterApplication(UUID posterId, UUID applicationId) {
        TaskApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        Task task = requireTask(application.getTaskId());
        if (!task.getPosterId().equals(posterId)) {
            throw new BusinessException(ErrorCode.APPLICATION_NOT_FOUND);
        }
        return application;
    }

    /** Nguoi xem phai la Poster (chu task) hoac chinh Tasker cua application nay. */
    private void requireParty(UUID viewerId, UUID applicationId) {
        TaskApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        Task task = requireTask(application.getTaskId());
        boolean isParty = viewerId.equals(task.getPosterId()) || viewerId.equals(application.getTaskerId());
        if (!isParty) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    private Task requireTask(UUID taskId) {
        return taskRepository.findById(taskId).orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_FOUND));
    }

    /** Chi dang chi phi phat sinh duoc khi cong viec dang ASSIGNED (da giao, chua ket thuc). */
    private void requireAssigned(Task task) {
        if (task.getStatus() != TaskStatus.ASSIGNED) {
            throw new BusinessException(ErrorCode.TASK_NOT_ASSIGNED_FOR_EXTRA_COST);
        }
    }

    /** Chi dung duoc khi booking cua application nay chon FULL_ESCROW - tu 2026-10-15 CHI con gate topUp(), khong con gate submit(). */
    private void requireFullEscrow(UUID applicationId) {
        BookingEscrowSummary escrow = bookingFacade.getEscrowBreakdown(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        if (escrow.paymentMethod() != PaymentMethod.FULL_ESCROW) {
            throw new BusinessException(ErrorCode.EXTRA_COST_NOT_ALLOWED_FOR_PAYMENT_METHOD);
        }
    }

    /** 1 batch phai ton tai, thuoc dung application, va dang PENDING - dung chung cho approve/reject. */
    private TaskExtraCostBatch requirePendingBatch(UUID applicationId, UUID batchId) {
        TaskExtraCostBatch batch = batchRepository.findByIdAndApplicationId(batchId, applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXTRA_COST_BATCH_NOT_FOUND));
        if (batch.getStatus() != ExtraCostBatchStatus.PENDING) {
            throw new BusinessException(ErrorCode.EXTRA_COST_BATCH_NOT_PENDING);
        }
        return batch;
    }

    /** 1 batch phai ton tai, thuoc dung application, va dang PENDING hoac APPROVED - dung cho withdraw() (yeu cau nguoi dung 2026-10-29, mo rong ngoai PENDING). */
    private TaskExtraCostBatch requireWithdrawableBatch(UUID applicationId, UUID batchId) {
        TaskExtraCostBatch batch = batchRepository.findByIdAndApplicationId(batchId, applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXTRA_COST_BATCH_NOT_FOUND));
        if (batch.getStatus() != ExtraCostBatchStatus.PENDING && batch.getStatus() != ExtraCostBatchStatus.APPROVED) {
            throw new BusinessException(ErrorCode.EXTRA_COST_BATCH_NOT_WITHDRAWABLE);
        }
        return batch;
    }

    private List<TaskExtraCostItem> toItemEntities(UUID batchId, List<ExtraCostItemInput> items, Instant now) {
        List<TaskExtraCostItem> entities = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ExtraCostItemInput input = items.get(i);
            entities.add(TaskExtraCostItem.of(UUID.randomUUID(), batchId, input.name(), input.minAmount(),
                    input.maxAmount(), input.photoUrl(), i, now));
        }
        return entities;
    }

    private String describeReason(ExtraCostWithdrawReason reasonCode) {
        if (reasonCode == null) {
            return "không rõ";
        }
        return switch (reasonCode) {
            case OUT_OF_STOCK -> "hết hàng";
            case WRONG_SPEC -> "không đúng mẫu";
            case PRICE_MISMATCH -> "chênh giá";
            case OTHER -> "khác";
        };
    }

    /**
     * Revert "lazy" cho 2 truong hop (khong them scheduled job moi, quyet dinh nguoi dung
     * 2026-10-14 va 2026-10-29): (1) batch APPROVED da qua confirmDeadlineAt (6h) ma Tasker chua
     * confirmPrice() - tu EXPIRED; (2) phien "Nap" gan nhat cua booking nay da FAILED han (het 15
     * phut, xem PaymentEscrowTopupExpiryJob) VA van con batch CONFIRMED chua thuc su duoc giu tien
     * (tong CONFIRMED > phan "extra" that su da held) - coi nhu Poster khong dong y nua, chuyen
     * TOAN BO batch CONFIRMED hien tai sang EXPIRED (don gian hoa theo dung loi nguoi dung xac
     * nhan "coi nhu Poster khong dong y nua", khong co rang buoc phai tra ve dung 1 phan). Khong
     * lam gi (khong ghi DB) neu khong co dieu kien tren - tranh ghi thua moi lan doc. Goi method
     * nay PHAI nam trong transaction KHONG readOnly (xem Javadoc getSummary()).
     */
    private void expireStaleBatches(List<TaskExtraCostBatch> batches, BookingEscrowSummary escrow) {
        Instant now = clock.instant();
        for (TaskExtraCostBatch batch : batches) {
            if (batch.getStatus() == ExtraCostBatchStatus.APPROVED && batch.getConfirmDeadlineAt() != null
                    && now.isAfter(batch.getConfirmDeadlineAt())) {
                batch.expire(now);
            }
        }

        if (!escrow.latestTopupExpired()) {
            return;
        }
        long confirmedExtraTotal = batches.stream()
                .filter(batch -> batch.getStatus() == ExtraCostBatchStatus.CONFIRMED)
                .mapToLong(batch -> batch.getTotalAmount() == null ? 0L : batch.getTotalAmount())
                .sum();
        long heldExtra = Math.max(0, escrow.heldAmount() - escrow.feeBaseAmount());
        if (confirmedExtraTotal <= heldExtra) {
            return; // Khong co phan CONFIRMED nao chua duoc giu tien - khong co gi de revert.
        }
        for (TaskExtraCostBatch batch : batches) {
            if (batch.getStatus() == ExtraCostBatchStatus.CONFIRMED) {
                batch.expire(now);
            }
        }
    }

    /**
     * Ghep feeBaseAmount/paymentMethod/heldAmount that (qua BookingFacade) voi danh sach batch
     * CONFIRMED + batch APPROVED (dang cho Tasker di mua + confirm) + batch dang cho (neu co)
     * thanh 1 ExtraCostMoneySummaryResponse day du. requiredTotal = feeBaseAmount + tong cac batch
     * CONFIRMED (confirmedExtraTotal); deltaNeeded = phan con thieu so voi heldAmount hien tai
     * (khong am - da du hoac thua thi deltaNeeded = 0).
     *
     * <p>Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW (luong "tra tien mat")
     * deltaNeeded LUON = 0, bat ke requiredTotal/heldAmount - booking nay khong bao gio giu tien
     * qua PayOS (heldAmount luon = 0, xem BookingFacadeImpl.getEscrowBreakdown()) nen cong thuc
     * "con thieu so voi heldAmount" khong co y nghia: requiredTotal o day la TONG TIEN MAT Poster
     * se dua cho Tasker luc nghiem thu (da gom ca phat sinh da CONFIRMED), khong phai so can nap
     * qua he thong - FE dung requiredTotal de hien thi, KHONG hien nut "Nap" (topUp() da gate lai
     * o requireFullEscrow(), xem Javadoc topUp()).
     */
    private ExtraCostMoneySummaryResponse buildSummary(UUID applicationId) {
        BookingEscrowSummary escrow = bookingFacade.getEscrowBreakdown(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOOKING_NOT_FOUND));
        List<TaskExtraCostBatch> batches = batchRepository.findByApplicationIdOrderByCreatedAtAsc(applicationId);
        expireStaleBatches(batches, escrow);
        Map<UUID, List<TaskExtraCostItem>> itemsByBatchId = itemRepository
                .findByBatchIdInOrderBySortOrderAsc(batches.stream().map(TaskExtraCostBatch::getId).toList())
                .stream().collect(Collectors.groupingBy(TaskExtraCostItem::getBatchId));

        List<ExtraCostBatchResponse> confirmedBatches = batches.stream()
                .filter(batch -> batch.getStatus() == ExtraCostBatchStatus.CONFIRMED)
                .map(batch -> toBatchResponse(batch, itemsByBatchId.getOrDefault(batch.getId(), List.of())))
                .toList();
        List<ExtraCostBatchResponse> approvedBatches = batches.stream()
                .filter(batch -> batch.getStatus() == ExtraCostBatchStatus.APPROVED)
                .map(batch -> toBatchResponse(batch, itemsByBatchId.getOrDefault(batch.getId(), List.of())))
                .toList();
        ExtraCostBatchResponse pendingBatch = batches.stream()
                .filter(batch -> batch.getStatus() == ExtraCostBatchStatus.PENDING)
                .findFirst()
                .map(batch -> toBatchResponse(batch, itemsByBatchId.getOrDefault(batch.getId(), List.of())))
                .orElse(null);

        long confirmedExtraTotal = confirmedBatches.stream()
                .mapToLong(response -> response.totalAmount() == null ? 0L : response.totalAmount())
                .sum();
        long requiredTotal = escrow.feeBaseAmount() + confirmedExtraTotal;
        long deltaNeeded = escrow.paymentMethod() == PaymentMethod.FEE_ONLY_ESCROW
                ? 0L
                : Math.max(0, requiredTotal - escrow.heldAmount());
        return new ExtraCostMoneySummaryResponse(escrow.feeBaseAmount(), escrow.paymentMethod(), escrow.heldAmount(),
                confirmedBatches, approvedBatches, pendingBatch, confirmedExtraTotal, requiredTotal, deltaNeeded,
                escrow.pendingTopupCheckoutUrl(), escrow.pendingTopupExpiresAt());
    }

    /**
     * Tong cac batch da CONFIRMED (gia thuc te) cua 1 application - dung de TaskApplicationService
     * tinh lai phi nen tang khi Poster "Xac nhan hoan tat" cho booking tien mat (FEE_ONLY_ESCROW,
     * quyet dinh nguoi dung 2026-10-15), vi BookingFacadeImpl.confirmCompletion() khong tu biet
     * gi ve cac batch chi phi phat sinh (song o module Task, Booking khong duoc doc nguoc). Doi
     * ten tu getApprovedExtraTotal() (yeu cau nguoi dung 2026-10-29) vi gio APPROVED chi la
     * KHOANG GIA chua chot, chi CONFIRMED moi la so tien thuc te. Khong gate quyen rieng - CHI goi
     * tu TaskApplicationService (da gate quyen o day do truoc khi goi), khong phai endpoint cong
     * khai.
     */
    @Transactional(readOnly = true)
    public long getConfirmedExtraTotal(UUID applicationId) {
        return batchRepository.findByApplicationIdOrderByCreatedAtAsc(applicationId).stream()
                .filter(batch -> batch.getStatus() == ExtraCostBatchStatus.CONFIRMED)
                .mapToLong(batch -> batch.getTotalAmount() == null ? 0L : batch.getTotalAmount())
                .sum();
    }

    private ExtraCostBatchResponse toBatchResponse(TaskExtraCostBatch batch, List<TaskExtraCostItem> items) {
        List<ExtraCostItemResponse> itemResponses = items.stream()
                .map(item -> new ExtraCostItemResponse(item.getId(), item.getName(), item.getMinAmount(),
                        item.getMaxAmount(), item.getActualAmount(), item.getPhotoUrl(), item.getReceiptPhotoUrl()))
                .toList();
        String reviewedByName = batch.getReviewedByAccountId() != null
                ? resolveDisplayName(batch.getReviewedByAccountId()) : null;
        return new ExtraCostBatchResponse(batch.getId(), batch.getBatchNo(), batch.getStatus(), batch.getNote(),
                itemResponses, batch.getTotalAmount(), batch.getTotalMinAmount(), batch.getTotalMaxAmount(),
                batch.getSubmittedByAccountId(), resolveDisplayName(batch.getSubmittedByAccountId()),
                batch.getSubmittedAt(), batch.getReviewedByAccountId(), reviewedByName, batch.getReviewedAt(),
                batch.getConfirmDeadlineAt(), batch.getConfirmedAt(), batch.getWithdrawReasonCode(),
                batch.getWithdrawReasonNote());
    }

    private String resolveDisplayName(UUID accountId) {
        return userFacade.findProfile(accountId).map(UserProfileSummary::fullName).orElse(null);
    }
}
