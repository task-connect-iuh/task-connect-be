package vn.taskconnect.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.PaymentMethod;
import vn.taskconnect.booking.api.dto.BookingEscrowSummary;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.task.api.ExtraCostBatchStatus;
import vn.taskconnect.task.api.ExtraCostWithdrawReason;
import vn.taskconnect.task.api.event.ExtraCostRejectedEvent;
import vn.taskconnect.task.api.event.ExtraCostSubmittedEvent;
import vn.taskconnect.task.dto.request.ConfirmExtraCostPriceRequest;
import vn.taskconnect.task.dto.request.ConfirmExtraCostPriceRequest.ConfirmedItemPrice;
import vn.taskconnect.task.dto.request.ExtraCostItemInput;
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
import vn.taskconnect.user.api.LocationType;
import vn.taskconnect.task.api.SuppliesStatus;

/**
 * Unit test thuan tuy cho TaskExtraCostService.submit() - trong tam vao 3 gate nghiep vu
 * (ASSIGNED, FULL_ESCROW, khong co batch PENDING khac) vi day la dieu kien duy nhat quyet dinh
 * Tasker co dang duoc chi phi phat sinh hay khong, xem docs/PROGRESS-TASK-TASKER-MODULE.md.
 */
class TaskExtraCostServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-02T10:00:00Z");
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();

    private final TaskApplicationRepository applicationRepository = mock(TaskApplicationRepository.class);
    private final TaskRepository taskRepository = mock(TaskRepository.class);
    private final TaskExtraCostBatchRepository batchRepository = mock(TaskExtraCostBatchRepository.class);
    private final TaskExtraCostItemRepository itemRepository = mock(TaskExtraCostItemRepository.class);
    private final BookingFacade bookingFacade = mock(BookingFacade.class);
    private final ChatFacade chatFacade = mock(ChatFacade.class);
    private final UserFacade userFacade = mock(UserFacade.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final TaskExtraCostRealtimePublisher realtimePublisher = mock(TaskExtraCostRealtimePublisher.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final TaskExtraCostService service = new TaskExtraCostService(
            applicationRepository, taskRepository, batchRepository, itemRepository, bookingFacade, chatFacade,
            userFacade, clock, realtimePublisher, eventPublisher);

    private static Task openTask() {
        return Task.createOpen(TASK_ID, POSTER_ID, UUID.randomUUID(), "Sửa ống nước", "Mô tả", "123 Lê Lợi",
                BigDecimal.valueOf(10.77), BigDecimal.valueOf(106.7), LocationType.NHA_RIENG, null,
                SuppliesStatus.FULL, null, 500_000L, FIXED_NOW, 1, FIXED_NOW);
    }

    private static TaskApplication applicationOf(UUID taskerId) {
        return TaskApplication.submit(APPLICATION_ID, TASK_ID, taskerId, null, null, FIXED_NOW);
    }

    private static List<ExtraCostItemInput> oneItem() {
        return List.of(new ExtraCostItemInput("Cụm vòi rửa gắn tường mới", 150_000L, 180_000L, null));
    }

    @Test
    void should_throwTaskNotAssigned_when_taskStillOpen() {
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(openTask()));

        assertThatThrownBy(() -> service.submit(TASKER_ID, APPLICATION_ID, null, oneItem()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.TASK_NOT_ASSIGNED_FOR_EXTRA_COST);
    }

    /**
     * Addendum (quyet dinh nguoi dung 2026-10-15) - FEE_ONLY_ESCROW (luong "tra tien mat") TU DAY
     * cung dung duoc chi phi phat sinh (truoc do bi chan hoan toan, xem test cu DA XOA
     * should_throwNotAllowedForPaymentMethod_when_bookingIsFeeOnlyEscrow) - khac biet DUY NHAT voi
     * FULL_ESCROW la khong can "Nap" (gate rieng chuyen sang topUp(), xem
     * should_throwNotAllowedForPaymentMethod_when_topUpCalledOnFeeOnlyEscrow ben duoi).
     */
    @Test
    void should_saveBatch_when_bookingIsFeeOnlyEscrow() {
        Task task = openTask();
        task.assignTo(FIXED_NOW);
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(bookingFacade.getEscrowBreakdown(APPLICATION_ID)).thenReturn(Optional.of(
                new BookingEscrowSummary(UUID.randomUUID(), 500_000L, PaymentMethod.FEE_ONLY_ESCROW, 0L,
                        EscrowHoldStatus.PENDING, null, false, null)));
        when(batchRepository.existsByApplicationIdAndStatus(APPLICATION_ID, ExtraCostBatchStatus.PENDING)).thenReturn(false);
        when(batchRepository.countByApplicationId(APPLICATION_ID)).thenReturn(0);
        when(batchRepository.save(any(TaskExtraCostBatch.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(batchRepository.findByApplicationIdOrderByCreatedAtAsc(APPLICATION_ID)).thenReturn(List.of());
        when(itemRepository.findByBatchIdInOrderBySortOrderAsc(any())).thenReturn(List.of());
        when(userFacade.findProfile(any())).thenReturn(Optional.empty());

        ExtraCostMoneySummaryResponse result = service.submit(TASKER_ID, APPLICATION_ID, null, oneItem());

        verify(batchRepository).save(any(TaskExtraCostBatch.class));
        // Tien mat: deltaNeeded luon = 0 (khong co khai niem "con thieu so voi tien dang giu qua
        // PayOS" - xem Javadoc TaskExtraCostService.buildSummary()).
        assertThat(result.deltaNeeded()).isZero();
    }

    /** Gate requireFullEscrow() chuyen tu submit() sang topUp() (quyet dinh nguoi dung 2026-10-15) - tien mat khong bao gio can "Nap". */
    @Test
    void should_throwNotAllowedForPaymentMethod_when_topUpCalledOnFeeOnlyEscrow() {
        Task task = openTask();
        task.assignTo(FIXED_NOW);
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(bookingFacade.getEscrowBreakdown(APPLICATION_ID)).thenReturn(Optional.of(
                new BookingEscrowSummary(UUID.randomUUID(), 500_000L, PaymentMethod.FEE_ONLY_ESCROW, 0L,
                        EscrowHoldStatus.PENDING, null, false, null)));

        assertThatThrownBy(() -> service.topUp(POSTER_ID, APPLICATION_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXTRA_COST_NOT_ALLOWED_FOR_PAYMENT_METHOD);
    }

    @Test
    void should_throwBatchPending_when_anotherBatchAlreadyPending() {
        Task task = openTask();
        task.assignTo(FIXED_NOW);
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(bookingFacade.getEscrowBreakdown(APPLICATION_ID)).thenReturn(Optional.of(
                new BookingEscrowSummary(UUID.randomUUID(), 500_000L, PaymentMethod.FULL_ESCROW, 500_000L,
                        EscrowHoldStatus.HELD, null, false, null)));
        when(batchRepository.existsByApplicationIdAndStatus(APPLICATION_ID, ExtraCostBatchStatus.PENDING)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(TASKER_ID, APPLICATION_ID, null, oneItem()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXTRA_COST_BATCH_PENDING);
    }

    @Test
    void should_saveBatchWithSummedTotal_when_allGatesPass() {
        Task task = openTask();
        task.assignTo(FIXED_NOW);
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
        when(bookingFacade.getEscrowBreakdown(APPLICATION_ID)).thenReturn(Optional.of(
                new BookingEscrowSummary(UUID.randomUUID(), 500_000L, PaymentMethod.FULL_ESCROW, 500_000L,
                        EscrowHoldStatus.HELD, null, false, null)));
        when(batchRepository.existsByApplicationIdAndStatus(APPLICATION_ID, ExtraCostBatchStatus.PENDING)).thenReturn(false);
        when(batchRepository.countByApplicationId(APPLICATION_ID)).thenReturn(0);
        when(batchRepository.save(any(TaskExtraCostBatch.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(batchRepository.findByApplicationIdOrderByCreatedAtAsc(APPLICATION_ID)).thenReturn(List.of());
        when(itemRepository.findByBatchIdInOrderBySortOrderAsc(any())).thenReturn(List.of());
        when(userFacade.findProfile(any())).thenReturn(Optional.empty());

        List<ExtraCostItemInput> items = List.of(
                new ExtraCostItemInput("Cụm vòi rửa gắn tường mới", 150_000L, 180_000L, null),
                new ExtraCostItemInput("Công tháo đục ren cũ", 40_000L, 40_000L, null));
        ExtraCostMoneySummaryResponse result = service.submit(TASKER_ID, APPLICATION_ID, "Vòi cũ mục", items);

        ArgumentCaptor<TaskExtraCostBatch> batchCaptor = ArgumentCaptor.forClass(TaskExtraCostBatch.class);
        verify(batchRepository).save(batchCaptor.capture());
        assertThat(batchCaptor.getValue().getTotalMinAmount()).isEqualTo(190_000L);
        assertThat(batchCaptor.getValue().getTotalMaxAmount()).isEqualTo(220_000L);
        assertThat(batchCaptor.getValue().getTotalAmount()).isNull();
        assertThat(batchCaptor.getValue().getBatchNo()).isEqualTo(1);
        assertThat(batchCaptor.getValue().getStatus()).isEqualTo(ExtraCostBatchStatus.PENDING);
        verify(itemRepository).saveAll(any());
        verify(chatFacade).postExtraCostBatchMessageIfOpen(eq(APPLICATION_ID), eq(TASKER_ID), any());
        // Chua co batch nao CONFIRMED - requiredTotal chi = feeBaseAmount (xem Javadoc buildSummary()).
        assertThat(result.requiredTotal()).isEqualTo(500_000L);
        // Poster (chu task) duoc bao co batch moi can duyet.
        verify(eventPublisher).publishEvent(
                new ExtraCostSubmittedEvent(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID, 220_000L));
    }

    @Test
    void should_publishRejectedEventForTasker_when_posterRejectsPendingBatch() {
        UUID batchId = UUID.randomUUID();
        TaskExtraCostBatch pending = TaskExtraCostBatch.submit(batchId, 1, APPLICATION_ID, 220_000L, 220_000L, null,
                TASKER_ID, FIXED_NOW);
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(openTask()));
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(pending));
        when(bookingFacade.getEscrowBreakdown(APPLICATION_ID)).thenReturn(Optional.of(
                new BookingEscrowSummary(UUID.randomUUID(), 500_000L, PaymentMethod.FULL_ESCROW, 500_000L,
                        EscrowHoldStatus.HELD, null, false, null)));
        when(batchRepository.findByApplicationIdOrderByCreatedAtAsc(APPLICATION_ID)).thenReturn(List.of());
        when(itemRepository.findByBatchIdInOrderBySortOrderAsc(any())).thenReturn(List.of());
        when(userFacade.findProfile(any())).thenReturn(Optional.empty());

        service.reject(POSTER_ID, APPLICATION_ID, batchId);

        assertThat(pending.getStatus()).isEqualTo(ExtraCostBatchStatus.REJECTED);
        // Tasker da gui batch duoc bao bi tu choi, kem so tien cua batch do.
        verify(eventPublisher).publishEvent(
                new ExtraCostRejectedEvent(APPLICATION_ID, TASK_ID, POSTER_ID, TASKER_ID, 220_000L));
    }

    private static TaskExtraCostBatch approvedBatch(UUID batchId, long minAmount, long maxAmount, Instant now) {
        TaskExtraCostBatch batch = TaskExtraCostBatch.submit(batchId, 1, APPLICATION_ID, minAmount, maxAmount, null,
                TASKER_ID, now);
        batch.approve(POSTER_ID, now);
        return batch;
    }

    private static TaskExtraCostItem itemOf(UUID itemId, UUID batchId, long minAmount, long maxAmount) {
        return TaskExtraCostItem.of(itemId, batchId, "Cụm vòi rửa gắn tường mới", minAmount, maxAmount, null, 0,
                FIXED_NOW);
    }

    private void stubEscrow(PaymentMethod method, long heldAmount) {
        when(bookingFacade.getEscrowBreakdown(APPLICATION_ID)).thenReturn(Optional.of(
                new BookingEscrowSummary(UUID.randomUUID(), 500_000L, method, heldAmount, EscrowHoldStatus.HELD,
                        null, false, null)));
    }

    @Test
    void should_confirmPrice_when_actualAmountWithinApprovedRange() {
        UUID batchId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        TaskExtraCostBatch batch = approvedBatch(batchId, 150_000L, 180_000L, FIXED_NOW);
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(batch));
        when(itemRepository.findByBatchIdOrderBySortOrderAsc(batchId))
                .thenReturn(List.of(itemOf(itemId, batchId, 150_000L, 180_000L)));
        when(batchRepository.findByApplicationIdOrderByCreatedAtAsc(APPLICATION_ID)).thenReturn(List.of(batch));
        when(itemRepository.findByBatchIdInOrderBySortOrderAsc(any())).thenReturn(List.of());
        when(userFacade.findProfile(any())).thenReturn(Optional.empty());
        stubEscrow(PaymentMethod.FULL_ESCROW, 500_000L);

        ConfirmExtraCostPriceRequest request = new ConfirmExtraCostPriceRequest(
                List.of(new ConfirmedItemPrice(itemId, 165_000L, "https://example.com/receipt.jpg")));
        ExtraCostMoneySummaryResponse result = service.confirmPrice(TASKER_ID, APPLICATION_ID, batchId, request);

        assertThat(batch.getStatus()).isEqualTo(ExtraCostBatchStatus.CONFIRMED);
        assertThat(batch.getTotalAmount()).isEqualTo(165_000L);
        verify(chatFacade).postSystemMessageIfOpen(eq(APPLICATION_ID), any());
    }

    @Test
    void should_throwActualAmountOutOfRange_when_confirmPriceAboveApprovedMax() {
        UUID batchId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        TaskExtraCostBatch batch = approvedBatch(batchId, 150_000L, 180_000L, FIXED_NOW);
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(batch));
        when(itemRepository.findByBatchIdOrderBySortOrderAsc(batchId))
                .thenReturn(List.of(itemOf(itemId, batchId, 150_000L, 180_000L)));

        ConfirmExtraCostPriceRequest request = new ConfirmExtraCostPriceRequest(
                List.of(new ConfirmedItemPrice(itemId, 200_000L, "https://example.com/receipt.jpg")));

        assertThatThrownBy(() -> service.confirmPrice(TASKER_ID, APPLICATION_ID, batchId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXTRA_COST_ACTUAL_AMOUNT_OUT_OF_RANGE);
        assertThat(batch.getStatus()).isEqualTo(ExtraCostBatchStatus.APPROVED);
    }

    @Test
    void should_expireAndThrow_when_confirmPriceCalledAfterSixHourDeadline() {
        UUID batchId = UUID.randomUUID();
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        TaskExtraCostBatch batch = approvedBatch(batchId, 150_000L, 180_000L, FIXED_NOW);
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(batch));

        Clock laterClock = Clock.fixed(FIXED_NOW.plusSeconds(7 * 3600), ZoneOffset.UTC);
        TaskExtraCostService lateService = new TaskExtraCostService(applicationRepository, taskRepository,
                batchRepository, itemRepository, bookingFacade, chatFacade, userFacade, laterClock,
                realtimePublisher, eventPublisher);
        ConfirmExtraCostPriceRequest request = new ConfirmExtraCostPriceRequest(List.of());

        assertThatThrownBy(() -> lateService.confirmPrice(TASKER_ID, APPLICATION_ID, batchId, request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXTRA_COST_CONFIRM_DEADLINE_PASSED);
        assertThat(batch.getStatus()).isEqualTo(ExtraCostBatchStatus.EXPIRED);
    }

    @Test
    void should_requireReason_when_withdrawingApprovedBatch() {
        UUID batchId = UUID.randomUUID();
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        TaskExtraCostBatch batch = approvedBatch(batchId, 150_000L, 180_000L, FIXED_NOW);
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(batch));

        assertThatThrownBy(() -> service.withdraw(TASKER_ID, APPLICATION_ID, batchId, null, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXTRA_COST_WITHDRAW_REASON_REQUIRED);
    }

    @Test
    void should_requireReasonNote_when_withdrawReasonIsOther() {
        UUID batchId = UUID.randomUUID();
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        TaskExtraCostBatch batch = approvedBatch(batchId, 150_000L, 180_000L, FIXED_NOW);
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(batch));

        assertThatThrownBy(
                () -> service.withdraw(TASKER_ID, APPLICATION_ID, batchId, ExtraCostWithdrawReason.OTHER, " "))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EXTRA_COST_WITHDRAW_REASON_NOTE_REQUIRED);
    }

    @Test
    void should_withdrawApprovedBatch_when_reasonProvided() {
        UUID batchId = UUID.randomUUID();
        when(applicationRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(applicationOf(TASKER_ID)));
        TaskExtraCostBatch batch = approvedBatch(batchId, 150_000L, 180_000L, FIXED_NOW);
        when(batchRepository.findByIdAndApplicationId(batchId, APPLICATION_ID)).thenReturn(Optional.of(batch));
        when(batchRepository.findByApplicationIdOrderByCreatedAtAsc(APPLICATION_ID)).thenReturn(List.of(batch));
        when(itemRepository.findByBatchIdInOrderBySortOrderAsc(any())).thenReturn(List.of());
        when(userFacade.findProfile(any())).thenReturn(Optional.empty());
        stubEscrow(PaymentMethod.FULL_ESCROW, 500_000L);

        service.withdraw(TASKER_ID, APPLICATION_ID, batchId, ExtraCostWithdrawReason.PRICE_MISMATCH, null);

        assertThat(batch.getStatus()).isEqualTo(ExtraCostBatchStatus.WITHDRAWN);
        assertThat(batch.getWithdrawReasonCode()).isEqualTo(ExtraCostWithdrawReason.PRICE_MISMATCH);
        verify(chatFacade).postSystemMessageIfOpen(eq(APPLICATION_ID), any());
    }
}
