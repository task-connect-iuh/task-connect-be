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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.common.config.AppFrontendProperties;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.payment.api.BankAccountStatus;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.api.dto.BankAccountSummary;
import vn.taskconnect.payment.api.dto.EscrowHoldSummary;
import vn.taskconnect.payment.api.dto.EscrowTopupSummary;
import vn.taskconnect.payment.api.dto.WithdrawRequestSummary;
import vn.taskconnect.payment.entity.PaymentBankAccount;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentBankAccountRepository;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;
import vn.taskconnect.payment.repository.PlatformFeeObligationRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.VerifiedIdentitySummary;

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
    private final PaymentBankAccountRepository bankAccountRepository = mock(PaymentBankAccountRepository.class);
    private final PaymentWithdrawRequestRepository withdrawRequestRepository = mock(
            PaymentWithdrawRequestRepository.class);
    private final PlatformFeeObligationRepository feeObligationRepository = mock(PlatformFeeObligationRepository.class);
    private final PayOsClient payOsClient = mock(PayOsClient.class);
    private final AdminFacade adminFacade = mock(AdminFacade.class);
    private final UserFacade userFacade = mock(UserFacade.class);
    private final ComplaintFacade complaintFacade = mock(ComplaintFacade.class);
    private final AesEncryptionService encryptionService = mock(AesEncryptionService.class);
    private final AppFrontendProperties frontendProperties = new AppFrontendProperties("https://app.test");
    private final OutboxPublisher outboxPublisher = mock(OutboxPublisher.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentFacadeImpl facade = new PaymentFacadeImpl(
            walletRepository, transactionRepository, escrowHoldRepository, escrowTopupRepository,
            bankAccountRepository, withdrawRequestRepository, feeObligationRepository, payOsClient, adminFacade,
            userFacade, complaintFacade, encryptionService, frontendProperties, outboxPublisher, transactionManager,
            clock);

    {
        // Mac dinh khong co no hoan tien qua han - tra nguyen so tien goc, mirror hanh vi that
        // cua ComplaintFacade.applyPayoutTowardRefundDebt() khi Tasker khong co RefundObligation OVERDUE.
        when(complaintFacade.applyPayoutTowardRefundDebt(any(), anyLong()))
                .thenAnswer(invocation -> invocation.getArgument(1));
    }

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
        when(payOsClient.createPaymentLink(eq(123L), eq(500_000L), any(), any(), any(), any())).thenReturn(
                new PayOsClient.PaymentLink(null, null, null, 500_000L, null, 123L, null, null, "PENDING", null,
                        "https://pay.payos.vn/web/abc", null));
        stubTransactionTemplateToRunCallback();

        EscrowHoldSummary summary = facade.requestCheckoutLink(BOOKING_ID);

        assertThat(summary.checkoutUrl()).isEqualTo("https://pay.payos.vn/web/abc");
        assertThat(hold.getCheckoutUrl()).isEqualTo("https://pay.payos.vn/web/abc");
        assertThat(hold.getPayosOrderCode()).isEqualTo("123");
    }

    @Test
    void should_sendExpiredAtEqualToHoldDeadline_when_requestCheckoutLinkCalled() {
        // Lop CHAN duong mat tien (bao cao nguoi dung 2026-11-14): link PayOS phai tu dong dong
        // DUNG luc hold het han, neu khong Poster van chuyen khoan duoc sau khi
        // PaymentEscrowExpiryJob da huy booking. Tre hon bao nhieu la cua so mat tien bay nhieu,
        // nen test khoa cung "dung bang expiresAt", don vi GIAY (PayOS khong nhan milli).
        Instant deadline = FIXED_NOW.plusSeconds(900);
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, deadline, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(payOsClient.generateOrderCode()).thenReturn(123L);
        when(payOsClient.createPaymentLink(anyLong(), anyLong(), any(), any(), any(), any())).thenReturn(
                new PayOsClient.PaymentLink(null, null, null, 500_000L, null, 123L, null, null, "PENDING", null,
                        "https://pay.payos.vn/web/abc", null));
        stubTransactionTemplateToRunCallback();

        facade.requestCheckoutLink(BOOKING_ID);

        ArgumentCaptor<Long> expiredAtCaptor = ArgumentCaptor.forClass(Long.class);
        verify(payOsClient).createPaymentLink(anyLong(), anyLong(), any(), any(), any(), expiredAtCaptor.capture());
        assertThat(expiredAtCaptor.getValue()).isEqualTo(deadline.getEpochSecond());
    }

    @Test
    void should_returnExistingCheckoutUrl_when_requestCheckoutLinkCalledTwice() {
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW.plusSeconds(900), FIXED_NOW);
        hold.attachCheckoutUrl("123", "https://pay.payos.vn/web/abc", FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));

        EscrowHoldSummary summary = facade.requestCheckoutLink(BOOKING_ID);

        assertThat(summary.checkoutUrl()).isEqualTo("https://pay.payos.vn/web/abc");
        verify(payOsClient, never()).createPaymentLink(anyLong(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void should_throwPayOsUnavailable_when_createPaymentLinkFails() {
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW.plusSeconds(900), FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(payOsClient.generateOrderCode()).thenReturn(123L);
        when(payOsClient.createPaymentLink(anyLong(), anyLong(), any(), any(), any(), any()))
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
                FIXED_NOW, FIXED_NOW);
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
                FIXED_NOW, FIXED_NOW);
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
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L, FIXED_NOW,
                FIXED_NOW);
        when(escrowTopupRepository.findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(hold.getId(),
                EscrowTopupStatus.PENDING)).thenReturn(Optional.of(topup));
        when(escrowTopupRepository.findById(topup.getId())).thenReturn(Optional.of(topup));
        when(payOsClient.generateOrderCode()).thenReturn(456L);
        when(payOsClient.createPaymentLink(eq(456L), eq(220_000L), any(), any(), any(), any())).thenReturn(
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
        verify(payOsClient, never()).createPaymentLink(anyLong(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void should_creditTaskerWalletAndMarkReleased_when_releaseCalledOnHeldEscrow() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentWallet taskerWallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        when(walletRepository.findByAccountId(TASKER_ID)).thenReturn(Optional.of(taskerWallet));
        stubVerifiedBankAccountFor(TASKER_ID);

        EscrowHoldSummary summary = facade.release(BOOKING_ID, 460_000L);

        assertThat(summary.status()).isEqualTo(EscrowHoldStatus.RELEASED);
        // Checkpoint 8: release() cong ESCROW_RELEASE roi tru lai NGAY qua WITHDRAW_HOLD de tu
        // dong chi tra - balance ve lai 0 trong CUNG 1 lan goi, khong con dong lai cho Tasker tu rut.
        assertThat(taskerWallet.getBalance()).isEqualTo(0L);
        verify(transactionRepository, times(2)).save(any());
        verify(withdrawRequestRepository).save(any(PaymentWithdrawRequest.class));
    }

    @Test
    void should_createTaskerWallet_when_taskerHasNoWalletYet() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(walletRepository.findByAccountId(TASKER_ID)).thenReturn(Optional.empty());
        when(walletRepository.save(any(PaymentWallet.class))).thenAnswer(invocation -> invocation.getArgument(0));
        stubVerifiedBankAccountFor(TASKER_ID);

        facade.release(BOOKING_ID, 460_000L);

        verify(walletRepository, times(1)).save(any(PaymentWallet.class));
    }

    @Test
    void should_throwIllegalState_when_releaseCalledButTaskerHasNoVerifiedBankAccount() {
        // Khong nen xay ra thuc te (gate o Task/Matching/Booking da chan tu luc nhan viec) - vi
        // pham bat bien he thong, nem IllegalStateException de lo ro, khong am tham bo qua.
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentWallet taskerWallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        when(walletRepository.findByAccountId(TASKER_ID)).thenReturn(Optional.of(taskerWallet));
        when(bankAccountRepository.findByAccountIdOrderByCreatedAtDesc(TASKER_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> facade.release(BOOKING_ID, 460_000L)).isInstanceOf(IllegalStateException.class);
        verify(withdrawRequestRepository, never()).save(any());
    }

    private void stubVerifiedBankAccountFor(UUID accountId) {
        PaymentBankAccount account = PaymentBankAccount.pendingVerification(UUID.randomUUID(), accountId, "970436",
                "enc".getBytes(), "hash", "NGUYEN VAN DUC", FIXED_NOW);
        account.verify(FIXED_NOW);
        when(bankAccountRepository.findByAccountIdOrderByCreatedAtDesc(accountId)).thenReturn(List.of(account));
    }

    @Test
    void should_returnTrue_when_accountHasVerifiedBankAccount() {
        when(bankAccountRepository.existsByAccountIdAndStatus(TASKER_ID, BankAccountStatus.VERIFIED))
                .thenReturn(true);

        assertThat(facade.hasVerifiedBankAccount(TASKER_ID)).isTrue();
    }

    @Test
    void should_returnFalse_when_accountHasNoVerifiedBankAccount() {
        when(bankAccountRepository.existsByAccountIdAndStatus(TASKER_ID, BankAccountStatus.VERIFIED))
                .thenReturn(false);

        assertThat(facade.hasVerifiedBankAccount(TASKER_ID)).isFalse();
    }

    @Test
    void should_callPayOsAndMarkProcessing_when_payoutReleasedEarningsCalledOnPendingRequest() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        UUID bankAccountId = UUID.randomUUID();
        PaymentBankAccount bankAccount = PaymentBankAccount.pendingVerification(bankAccountId, TASKER_ID, "970436",
                "enc".getBytes(), "hash", "NGUYEN VAN DUC", FIXED_NOW);
        bankAccount.verify(FIXED_NOW);
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                bankAccountId, TASKER_ID, 460_000L, "release:" + BOOKING_ID, FIXED_NOW);
        when(withdrawRequestRepository.findByAccountIdAndIdempotencyKey(TASKER_ID, "release:" + BOOKING_ID))
                .thenReturn(Optional.of(request));
        when(bankAccountRepository.findByIdAndAccountId(bankAccountId, TASKER_ID)).thenReturn(Optional.of(bankAccount));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
        when(payOsClient.createPayout(any(), eq(460_000L), any(), eq("970436"), eq("0123456789"), any()))
                .thenReturn(new PayOsClient.Payout("payout-1", null, null, "PROCESSING", null));
        stubTransactionTemplateToRunCallback();
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));

        WithdrawRequestSummary summary = facade.payoutReleasedEarnings(BOOKING_ID);

        assertThat(summary.status()).isEqualTo(WithdrawRequestStatus.PROCESSING);
    }

    @Test
    void should_returnExistingStatus_when_payoutReleasedEarningsCalledTwice() {
        // Idempotent: da goi PayOS roi (khong con PENDING) - goi lai KHONG duoc goi PayOS lan 2.
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), TASKER_ID, 460_000L, "release:" + BOOKING_ID, FIXED_NOW);
        request.markProcessing("payout-1", FIXED_NOW);
        when(withdrawRequestRepository.findByAccountIdAndIdempotencyKey(TASKER_ID, "release:" + BOOKING_ID))
                .thenReturn(Optional.of(request));

        WithdrawRequestSummary summary = facade.payoutReleasedEarnings(BOOKING_ID);

        assertThat(summary.status()).isEqualTo(WithdrawRequestStatus.PROCESSING);
        verify(payOsClient, never()).createPayout(any(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void should_scheduleFirstRetry_when_payoutReleasedEarningsPayOsCallFailsOnFirstAttempt() {
        // Checkpoint 9: lan dau loi KHONG con hoan lai/nem loi ngay - hen gio thu lai (+1 phut,
        // xem PayoutRetryPolicy), balance VAN giu nguyen (dang "trong qua trinh thu lai").
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        UUID bankAccountId = UUID.randomUUID();
        PaymentBankAccount bankAccount = PaymentBankAccount.pendingVerification(bankAccountId, TASKER_ID, "970436",
                "enc".getBytes(), "hash", "NGUYEN VAN DUC", FIXED_NOW);
        bankAccount.verify(FIXED_NOW);
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                bankAccountId, TASKER_ID, 460_000L, "release:" + BOOKING_ID, FIXED_NOW);
        when(withdrawRequestRepository.findByAccountIdAndIdempotencyKey(TASKER_ID, "release:" + BOOKING_ID))
                .thenReturn(Optional.of(request));
        when(bankAccountRepository.findByIdAndAccountId(bankAccountId, TASKER_ID)).thenReturn(Optional.of(bankAccount));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
        when(payOsClient.createPayout(any(), anyLong(), any(), any(), any(), any()))
                .thenThrow(new PayOsApiException("createPayout", "01", "loi"));
        stubTransactionTemplateToRunCallback();
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));

        WithdrawRequestSummary summary = facade.payoutReleasedEarnings(BOOKING_ID);

        assertThat(summary.status()).isEqualTo(WithdrawRequestStatus.PENDING);
        assertThat(summary.retryCount()).isEqualTo(1);
        assertThat(summary.nextRetryAt()).isEqualTo(FIXED_NOW.plus(Duration.ofMinutes(1)));
        verify(walletRepository, never()).findByAccountIdForUpdate(any());
    }

    @Test
    void should_reverseBalanceAndFailPermanently_when_payoutReleasedEarningsFailsOnFinalAttempt() {
        // Lan thu thu 6 (MAX_ATTEMPTS) that bai - het nguong, hoan lai balance THAT SU va FAILED han.
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        UUID bankAccountId = UUID.randomUUID();
        PaymentBankAccount bankAccount = PaymentBankAccount.pendingVerification(bankAccountId, TASKER_ID, "970436",
                "enc".getBytes(), "hash", "NGUYEN VAN DUC", FIXED_NOW);
        bankAccount.verify(FIXED_NOW);
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                bankAccountId, TASKER_ID, 460_000L, "release:" + BOOKING_ID, FIXED_NOW);
        when(bankAccountRepository.findByIdAndAccountId(bankAccountId, TASKER_ID)).thenReturn(Optional.of(bankAccount));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
        when(payOsClient.createPayout(any(), anyLong(), any(), any(), any(), any()))
                .thenThrow(new PayOsApiException("createPayout", "01", "loi"));
        stubTransactionTemplateToRunCallback();
        PaymentWallet wallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        when(walletRepository.findByAccountIdForUpdate(TASKER_ID)).thenReturn(Optional.of(wallet));
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));

        // attemptsSoFar=5 nghia la lan nay la lan thu thu 6 (MAX_ATTEMPTS) - goi truc tiep
        // attemptPayout() (package-private) de mo phong dung tinh huong PaymentPayoutRetryJob goi
        // o lan thu cuoi, khong can dung lai het 5 lan truoc.
        WithdrawRequestSummary summary = facade.attemptPayout(request, TASKER_ID, 5);

        assertThat(summary.status()).isEqualTo(WithdrawRequestStatus.FAILED);
        assertThat(wallet.getBalance()).isEqualTo(460_000L);
        assertThat(request.getStatus()).isEqualTo(WithdrawRequestStatus.FAILED);
    }

    @Test
    void should_throwIllegalState_when_payoutReleasedEarningsCalledWithoutPriorRelease() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(withdrawRequestRepository.findByAccountIdAndIdempotencyKey(TASKER_ID, "release:" + BOOKING_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.payoutReleasedEarnings(BOOKING_ID)).isInstanceOf(IllegalStateException.class);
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
    void should_markRefundedWithoutTouchingWallet_when_refundCalledOnHeldEscrow() {
        // Tien hoan cho Poster KHONG con di qua vi noi bo: refund() chi doi trang thai hold, con
        // tien duoc chi ho ve DUNG tai khoan ngan hang nguon o payoutEscrowRefund() (chay ngoai
        // transaction, EscrowRefundPayoutJob goi). Test nay khoa cung "khong cong vi, khong sinh
        // wallet_transactions" - truoc do no ky vong nguoc lai va da lac hau so voi code.
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        PaymentWallet posterWallet = PaymentWallet.createEmpty(UUID.randomUUID(), POSTER_ID, FIXED_NOW);
        when(walletRepository.findByAccountId(POSTER_ID)).thenReturn(Optional.of(posterWallet));

        EscrowHoldSummary summary = facade.refund(BOOKING_ID);

        assertThat(summary.status()).isEqualTo(EscrowHoldStatus.REFUNDED);
        assertThat(summary.heldAmount()).isEqualTo(500_000L);
        assertThat(posterWallet.getBalance()).isZero();
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void should_notCreatePosterWallet_when_refundCalledAndPosterHasNoWalletYet() {
        // He qua cua tren: Poster chua tung co vi thi refund() cung khong duoc tao vi trong de
        // cho 1 khoan tien se khong bao gio chay qua do.
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                500_000L, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));
        when(walletRepository.findByAccountId(POSTER_ID)).thenReturn(Optional.empty());

        facade.refund(BOOKING_ID);

        verify(walletRepository, never()).save(any(PaymentWallet.class));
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

    // --- Checkpoint 7: lien ket tai khoan ngan hang + rut tien Tasker qua PayOS payout ---

    @Test
    void should_linkVerified_when_submittedNameMatchesKycAfterNormalization() {
        // KYC luu ten co dau/viet hoa thuong tu nhien, Tasker nhap ten theo kieu ngan hang (viet
        // hoa khong dau) - phai van khop sau khi chuan hoa ca 2 ben.
        when(userFacade.findVerifiedIdentity(TASKER_ID))
                .thenReturn(Optional.of(new VerifiedIdentitySummary(TASKER_ID, "Nguyễn Văn Đức")));
        when(encryptionService.encrypt(any())).thenReturn("enc".getBytes());
        when(bankAccountRepository.saveAndFlush(any(PaymentBankAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BankAccountSummary summary = facade.linkBankAccount(TASKER_ID, "970436", "0123456789",
                "NGUYEN VAN DUC");

        assertThat(summary.status()).isEqualTo(BankAccountStatus.VERIFIED);
        assertThat(summary.maskedAccountNumber()).isEqualTo("******6789");
    }

    @Test
    void should_throwBankAccountKycNotVerified_when_accountHasNoVerifiedKyc() {
        when(userFacade.findVerifiedIdentity(TASKER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.linkBankAccount(TASKER_ID, "970436", "0123456789", "NGUYEN VAN DUC"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BANK_ACCOUNT_KYC_NOT_VERIFIED);
        verify(bankAccountRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_throwBankAccountNameMismatch_when_submittedNameDiffersFromKyc() {
        when(userFacade.findVerifiedIdentity(TASKER_ID))
                .thenReturn(Optional.of(new VerifiedIdentitySummary(TASKER_ID, "Nguyễn Văn Đức")));

        assertThatThrownBy(() -> facade.linkBankAccount(TASKER_ID, "970436", "0123456789", "TRAN THI B"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BANK_ACCOUNT_NAME_MISMATCH);
        verify(bankAccountRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_throwBankAccountAlreadyLinked_when_sameAccountNumberLinkedTwice() {
        when(userFacade.findVerifiedIdentity(TASKER_ID))
                .thenReturn(Optional.of(new VerifiedIdentitySummary(TASKER_ID, "Nguyễn Văn Đức")));
        when(encryptionService.encrypt(any())).thenReturn("enc".getBytes());
        when(bankAccountRepository.saveAndFlush(any(PaymentBankAccount.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> facade.linkBankAccount(TASKER_ID, "970436", "0123456789", "NGUYEN VAN DUC"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.BANK_ACCOUNT_ALREADY_LINKED);
    }

    @Test
    void should_throwWithdrawRequestNotFound_when_retryTargetsUnknownOrForeignRequest() {
        UUID requestId = UUID.randomUUID();
        when(withdrawRequestRepository.findByIdAndAccountId(requestId, TASKER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.retryFailedPayout(TASKER_ID, requestId))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WITHDRAW_REQUEST_NOT_FOUND);
    }

    @Test
    void should_throwWithdrawRequestNotFailed_when_retryTargetsNonFailedRequest() {
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), TASKER_ID, 100_000L, "release:" + BOOKING_ID, FIXED_NOW);
        request.markProcessing("payout-1", FIXED_NOW);
        when(withdrawRequestRepository.findByIdAndAccountId(request.getId(), TASKER_ID))
                .thenReturn(Optional.of(request));

        assertThatThrownBy(() -> facade.retryFailedPayout(TASKER_ID, request.getId()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WITHDRAW_REQUEST_NOT_FAILED);
        verify(walletRepository, never()).findByAccountIdForUpdate(any());
    }

    @Test
    void should_throwInsufficientBalance_when_walletBalanceTooLowOnRetry() {
        UUID bankAccountId = UUID.randomUUID();
        PaymentWithdrawRequest request = failedRequest(bankAccountId, 100_000L);
        when(withdrawRequestRepository.findByIdAndAccountId(request.getId(), TASKER_ID))
                .thenReturn(Optional.of(request));
        stubTransactionTemplateToRunCallback();
        PaymentWallet wallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        wallet.deposit(50_000L, FIXED_NOW);
        when(walletRepository.findByAccountIdForUpdate(TASKER_ID)).thenReturn(Optional.of(wallet));

        assertThatThrownBy(() -> facade.retryFailedPayout(TASKER_ID, request.getId()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INSUFFICIENT_BALANCE);
        assertThat(wallet.getBalance()).isEqualTo(50_000L);
        verify(payOsClient, never()).createPayout(any(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void should_debitWalletAgainAndMarkProcessing_when_retryPayoutCallSucceeds() {
        UUID bankAccountId = UUID.randomUUID();
        PaymentBankAccount bankAccount = verifiedBankAccount(bankAccountId);
        PaymentWithdrawRequest request = failedRequest(bankAccountId, 100_000L);
        when(withdrawRequestRepository.findByIdAndAccountId(request.getId(), TASKER_ID))
                .thenReturn(Optional.of(request));
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        when(bankAccountRepository.findByIdAndAccountId(bankAccountId, TASKER_ID)).thenReturn(Optional.of(bankAccount));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
        stubTransactionTemplateToRunCallback();
        PaymentWallet wallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        wallet.deposit(200_000L, FIXED_NOW);
        when(walletRepository.findByAccountIdForUpdate(TASKER_ID)).thenReturn(Optional.of(wallet));
        when(payOsClient.createPayout(any(), eq(100_000L), any(), eq("970436"), eq("0123456789"), any()))
                .thenReturn(new PayOsClient.Payout("payout-1", null, null, "PROCESSING", null));

        WithdrawRequestSummary summary = facade.retryFailedPayout(TASKER_ID, request.getId());

        assertThat(wallet.getBalance()).isEqualTo(100_000L);
        assertThat(summary.status()).isEqualTo(WithdrawRequestStatus.PROCESSING);
        assertThat(request.getStatus()).isEqualTo(WithdrawRequestStatus.PROCESSING);
    }

    @Test
    void should_scheduleRetry_when_retryPayoutCallFailsAgain() {
        // Thu lai thu cong cung chi la 1 "lan thu dau" cua 1 chu ky moi - loi lan nay thi quay
        // lai y nguyen co che hen gio tu dong (PaymentPayoutRetryJob se nhat len), KHONG hoan lai
        // balance ngay (giong hanh vi lan dau tien o payoutReleasedEarnings()).
        UUID bankAccountId = UUID.randomUUID();
        PaymentBankAccount bankAccount = verifiedBankAccount(bankAccountId);
        PaymentWithdrawRequest request = failedRequest(bankAccountId, 100_000L);
        when(withdrawRequestRepository.findByIdAndAccountId(request.getId(), TASKER_ID))
                .thenReturn(Optional.of(request));
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        when(bankAccountRepository.findByIdAndAccountId(bankAccountId, TASKER_ID)).thenReturn(Optional.of(bankAccount));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
        stubTransactionTemplateToRunCallback();
        PaymentWallet wallet = PaymentWallet.createEmpty(UUID.randomUUID(), TASKER_ID, FIXED_NOW);
        wallet.deposit(200_000L, FIXED_NOW);
        when(walletRepository.findByAccountIdForUpdate(TASKER_ID)).thenReturn(Optional.of(wallet));
        when(payOsClient.createPayout(any(), anyLong(), any(), any(), any(), any()))
                .thenThrow(new PayOsApiException("createPayout", "01", "loi"));

        WithdrawRequestSummary summary = facade.retryFailedPayout(TASKER_ID, request.getId());

        assertThat(summary.status()).isEqualTo(WithdrawRequestStatus.PENDING);
        assertThat(summary.retryCount()).isEqualTo(1);
        assertThat(wallet.getBalance()).isEqualTo(100_000L);
    }

    /** 1 yeu cau chi tra da FAILED han (het nguong tu dong) - dung lam fixture cho cac test retryFailedPayout(). */
    private PaymentWithdrawRequest failedRequest(UUID bankAccountId, long amount) {
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                bankAccountId, TASKER_ID, amount, "release:" + BOOKING_ID, FIXED_NOW);
        for (int i = 0; i < 5; i++) {
            request.scheduleRetry("loi", i + 1, FIXED_NOW);
        }
        request.markFailed("loi han", FIXED_NOW);
        return request;
    }

    private PaymentBankAccount verifiedBankAccount(UUID id) {
        PaymentBankAccount account = PaymentBankAccount.pendingVerification(id, TASKER_ID, "970436",
                "enc".getBytes(), "hash", "NGUYEN VAN DUC", FIXED_NOW);
        account.verify(FIXED_NOW);
        return account;
    }
}
