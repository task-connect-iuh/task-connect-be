package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.config.AppFrontendProperties;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;

/**
 * Unit test thuan tuy (khong DB, khong Spring context) cho PaymentFacadeImpl - trong tam vao
 * holdInitial()/topUpToTarget() vi day la logic tien bac, rui ro cao nhat cua dot "escrow-lite"
 * 2026-10-02 (xem docs/PROGRESS-PAYMENT-MODULE.md). Tu 2026-10-07 them test cho release()
 * (giai ngan thuc, xem docs/PROGRESS-BOOKING-MODULE.md). Tu dot tich hop PayOS thuc, holdInitial()
 * chi con tao ban ghi PENDING (khong dung wallet nua) - them test cho requestCheckoutLink().
 */
class PaymentFacadeImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-02T10:00:00Z");
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();

    private final PaymentWalletRepository walletRepository = mock(PaymentWalletRepository.class);
    private final PaymentWalletTransactionRepository transactionRepository = mock(PaymentWalletTransactionRepository.class);
    private final PaymentEscrowHoldRepository escrowHoldRepository = mock(PaymentEscrowHoldRepository.class);
    private final PaymentEscrowTopupRepository escrowTopupRepository = mock(PaymentEscrowTopupRepository.class);
    private final PayOsClient payOsClient = mock(PayOsClient.class);
    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final AppFrontendProperties frontendProperties = new AppFrontendProperties("https://app.test");
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentFacadeImpl facade = new PaymentFacadeImpl(
            walletRepository, transactionRepository, escrowHoldRepository, escrowTopupRepository, payOsClient,
            adminFacade, frontendProperties, transactionManager, clock);

    @Test
    void should_createPendingHold_when_holdInitialCalled() {
        when(adminFacade.getEscrowPaymentTimeoutMinutes()).thenReturn(15L);
        when(escrowHoldRepository.save(any(PaymentEscrowHold.class))).thenAnswer(invocation -> invocation.getArgument(0));

        EscrowHoldSummary summary = facade.holdInitial(BOOKING_ID, POSTER_ID, TASKER_ID, 500_000L);

        assertThat(summary.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(summary.heldAmount()).isEqualTo(500_000L);
        assertThat(summary.status()).isEqualTo(EscrowHoldStatus.PENDING);
        assertThat(summary.checkoutUrl()).isNull();
        // Khong con dung vi Poster o buoc nay - mo hinh moi Poster thanh toan theo tung giao dich.
        verify(walletRepository, never()).save(any());
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void should_attachCheckoutUrl_when_requestCheckoutLinkCalledOnPendingHold() {
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW.plusSeconds(900), FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(payOsClient.generateOrderCode()).thenReturn(123L);
        when(payOsClient.createPaymentLink(eq(123L), eq(500_000L), any(), any(), any())).thenReturn(
                new PayOsClient.PaymentLink(null, null, null, 500_000L, null, 123L, null, null, "PENDING", null,
                        "https://pay.payos.vn/web/abc", null));
        stubTransactionTemplateToRunCallback();

        EscrowHoldSummary summary = facade.requestCheckoutLink(BOOKING_ID);

        assertThat(summary.checkoutUrl()).isEqualTo("https://pay.payos.vn/web/abc");
        assertThat(hold.getCheckoutUrl()).isEqualTo("https://pay.payos.vn/web/abc");
        assertThat(hold.getPayosOrderCode()).isEqualTo("123");
    }

    @Test
    void should_returnExistingCheckoutUrl_when_requestCheckoutLinkCalledTwice() {
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW.plusSeconds(900), FIXED_NOW);
        hold.attachCheckoutUrl("123", "https://pay.payos.vn/web/abc", FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));

        EscrowHoldSummary summary = facade.requestCheckoutLink(BOOKING_ID);

        assertThat(summary.checkoutUrl()).isEqualTo("https://pay.payos.vn/web/abc");
        verify(payOsClient, never()).createPaymentLink(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void should_throwPayOsUnavailable_when_createPaymentLinkFails() {
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW.plusSeconds(900), FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(payOsClient.generateOrderCode()).thenReturn(123L);
        when(payOsClient.createPaymentLink(anyLong(), anyLong(), any(), any(), any()))
                .thenThrow(new PayOsApiException("createPaymentLink", "01", "loi"));

        assertThatThrownBy(() -> facade.requestCheckoutLink(BOOKING_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.PAYOS_UNAVAILABLE);
        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.PENDING);
    }

    @SuppressWarnings("unchecked")
    private void stubTransactionTemplateToRunCallback() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
    }

    @Test
    void should_returnEmpty_when_targetNotGreaterThanCurrentHeld() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.empty());

        Optional<EscrowTopupSummary> summary = facade.topUpToTarget(BOOKING_ID, 500_000L);

        assertThat(summary).isEmpty();
        verify(escrowTopupRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_createPendingTopupForDeltaOnly_when_targetGreaterThanCurrentHeld() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.empty());
        when(escrowTopupRepository.saveAndFlush(any(PaymentEscrowTopup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Optional<EscrowTopupSummary> summary = facade.topUpToTarget(BOOKING_ID, 720_000L);

        // Chi tao phien cho dung phan chenh lech (220.000), khong tao lai tu dau, chua dong gi vao held_amount.
        assertThat(summary).isPresent();
        assertThat(summary.get().deltaAmount()).isEqualTo(220_000L);
        assertThat(summary.get().status()).isEqualTo(EscrowTopupStatus.PENDING);
        assertThat(hold.getHeldAmount()).isEqualTo(500_000L);
    }

    @Test
    void should_returnExistingPendingTopup_when_topUpToTargetCalledTwice() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentEscrowTopup existingPending = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L,
                FIXED_NOW);
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.of(existingPending));

        Optional<EscrowTopupSummary> summary = facade.topUpToTarget(BOOKING_ID, 720_000L);

        assertThat(summary).isPresent();
        assertThat(summary.get().id()).isEqualTo(existingPending.getId());
        verify(escrowTopupRepository, never()).saveAndFlush(any(PaymentEscrowTopup.class));
    }

    @Test
    void should_returnLosingSideExistingPendingTopup_when_doubleClickRacesPastEmptyCheckAndLosesUniqueConstraint() {
        // 2 request "Nap" gan nhu dong thoi (double-click) - ca hai thay chua co phien PENDING
        // nao, nhung chi 1 saveAndFlush() thanh cong (thua uq_payment_escrow_topups_pending, V79).
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentEscrowTopup winningPending = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L,
                FIXED_NOW);
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.empty(), Optional.of(winningPending));
        when(escrowTopupRepository.saveAndFlush(any(PaymentEscrowTopup.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));

        Optional<EscrowTopupSummary> summary = facade.topUpToTarget(BOOKING_ID, 720_000L);

        assertThat(summary).isPresent();
        assertThat(summary.get().id()).isEqualTo(winningPending.getId());
    }

    @Test
    void should_attachCheckoutUrl_when_requestTopupCheckoutLinkCalledOnPendingTopup() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L, FIXED_NOW);
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.of(topup));
        when(escrowTopupRepository.findById(topup.getId())).thenReturn(Optional.of(topup));
        when(payOsClient.generateOrderCode()).thenReturn(456L);
        when(payOsClient.createPaymentLink(eq(456L), eq(220_000L), any(), any(), any())).thenReturn(
                new PayOsClient.PaymentLink(null, null, null, 220_000L, null, 456L, null, null, "PENDING", null,
                        "https://pay.payos.vn/web/xyz", null));
        stubTransactionTemplateToRunCallback();

        Optional<EscrowTopupSummary> summary = facade.requestTopupCheckoutLink(BOOKING_ID);

        assertThat(summary).isPresent();
        assertThat(summary.get().checkoutUrl()).isEqualTo("https://pay.payos.vn/web/xyz");
        assertThat(topup.getPayosOrderCode()).isEqualTo("456");
    }

    @Test
    void should_returnEmpty_when_requestTopupCheckoutLinkCalledWithNoPendingTopup() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.empty());

        Optional<EscrowTopupSummary> summary = facade.requestTopupCheckoutLink(BOOKING_ID);

        assertThat(summary).isEmpty();
        verify(payOsClient, never()).createPaymentLink(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void should_creditTaskerWalletAndMarkReleased_when_releaseCalledOnHeldEscrow() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentWallet taskerWallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        when(walletRepository.findByAccountId(TASKER_ID)).thenReturn(Optional.of(taskerWallet));

        EscrowHoldSummary summary = facade.release(BOOKING_ID, 460_000L);

        assertThat(summary.status()).isEqualTo(EscrowHoldStatus.RELEASED);
        assertThat(taskerWallet.getBalance()).isEqualTo(460_000L);
        verify(transactionRepository, times(1)).save(any());
    }

    @Test
    void should_createTaskerWallet_when_taskerHasNoWalletYet() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(walletRepository.findByAccountId(TASKER_ID)).thenReturn(Optional.empty());
        when(walletRepository.save(any(PaymentWallet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        facade.release(BOOKING_ID, 460_000L);

        verify(walletRepository, times(1)).save(any(PaymentWallet.class));
    }

    @Test
    void should_throwEscrowNotFound_when_releaseCalledOnMissingEscrow() {
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.release(BOOKING_ID, 460_000L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ESCROW_NOT_FOUND);
    }

    @Test
    void should_throwEscrowNotHeld_when_releaseCalledTwice() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        hold.markReleased(FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));

        assertThatThrownBy(() -> facade.release(BOOKING_ID, 460_000L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ESCROW_NOT_HELD);
    }

    @Test
    void should_creditPosterWalletFullAmountAndMarkRefunded_when_refundCalledOnHeldEscrow() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentWallet posterWallet = PaymentWallet.createEmpty(UUID.randomUUID(), POSTER_ID, FIXED_NOW);
        when(walletRepository.findByAccountId(POSTER_ID)).thenReturn(Optional.of(posterWallet));

        EscrowHoldSummary summary = facade.refund(BOOKING_ID);

        assertThat(summary.status()).isEqualTo(EscrowHoldStatus.REFUNDED);
        assertThat(summary.heldAmount()).isEqualTo(500_000L);
        assertThat(posterWallet.getBalance()).isEqualTo(500_000L);
        verify(transactionRepository, times(1)).save(any());
    }

    @Test
    void should_createPosterWallet_when_refundCalledAndPosterHasNoWalletYet() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(walletRepository.findByAccountId(POSTER_ID)).thenReturn(Optional.empty());
        when(walletRepository.save(any(PaymentWallet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        facade.refund(BOOKING_ID);

        verify(walletRepository, times(1)).save(any(PaymentWallet.class));
    }

    @Test
    void should_throwEscrowNotFound_when_refundCalledOnMissingEscrow() {
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.refund(BOOKING_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ESCROW_NOT_FOUND);
    }

    @Test
    void should_throwEscrowNotHeld_when_refundCalledOnAlreadyReleasedEscrow() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        hold.markReleased(FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));

        assertThatThrownBy(() -> facade.refund(BOOKING_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ESCROW_NOT_HELD);
    }
}
