package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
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
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.payment.entity.LatePaymentRefund;
import vn.taskconnect.payment.entity.PaymentBankAccount;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.LatePaymentRefundRepository;
import vn.taskconnect.payment.repository.PaymentBankAccountRepository;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;
import vn.taskconnect.payment.repository.PlatformFeeObligationRepository;
import vn.taskconnect.support.PaperDataCsv;
import vn.taskconnect.user.api.UserFacade;

/**
 * Do DO ON DINH CUA KHOA IDEMPOTENCY tren ca ba nhanh chi ho PayOS cua he thong, va do LICH THU
 * LAI tu dong cua {@link PayoutRetryPolicy}. Khong goi PayOS that: {@link PayOsClient} duoc stub
 * nem {@link PayOsApiException} o moi lan goi, de bat buoc moi nhanh chay het chuoi thu lai cua no
 * va ghi lai chinh xac tham so ma nhanh do gui di o tung lan thu.
 *
 * <p><b>Tieu chi do.</b> PayOS nhan hai truong de nhan dien mot lenh chi trung lap: {@code
 * referenceId} trong than request, va header {@code x-idempotency-key}. Phep do dem so gia tri
 * PHAN BIET cua tung truong sau n lan thu lai cung mot khoan tien. Ky vong dung cua mot co che
 * idempotent la con so do bang 1 bat ke n - moi gia tri lon hon 1 nghia la lan thu sau trong mat
 * PayOS la mot lenh chi khac, nen neu lan truoc that ra da toi noi (ma minh mat ket noi nen khong
 * biet) thi khong con gi bao dam chong chi ho hai lan.
 *
 * <p><b>Pham vi.</b> Phep do chi noi ve tham so he thong GUI DI, khong noi ve cach PayOS thuc su
 * doi xu voi tham so do - viec PayOS co chong trung theo referenceId hay khong phai kiem chung
 * bang sandbox that, chua lam. Vi vay ket qua o day doc duoc nhu "nhanh nao con giu bao dam o muc
 * giao thuc, nhanh nao khong", khong doc duoc nhu "nhanh nao se chi ho hai lan".
 */
class PaymentPayoutIdempotencyMeasurementTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-15T03:00:00Z");
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();
    private static final long HELD_AMOUNT = 500_000L;
    private static final long NET_AMOUNT = 460_000L;
    /** So lan thu duoc quet - trung voi {@link PayoutRetryPolicy#MAX_ATTEMPTS}. */
    private static final int MAX_ATTEMPTS = PayoutRetryPolicy.MAX_ATTEMPTS;

    private final PaymentWalletRepository walletRepository = mock(PaymentWalletRepository.class);
    private final PaymentWalletTransactionRepository transactionRepository =
            mock(PaymentWalletTransactionRepository.class);
    private final PaymentEscrowHoldRepository escrowHoldRepository = mock(PaymentEscrowHoldRepository.class);
    private final PaymentEscrowTopupRepository escrowTopupRepository = mock(PaymentEscrowTopupRepository.class);
    private final PaymentBankAccountRepository bankAccountRepository = mock(PaymentBankAccountRepository.class);
    private final PaymentWithdrawRequestRepository withdrawRequestRepository =
            mock(PaymentWithdrawRequestRepository.class);
    private final PlatformFeeObligationRepository feeObligationRepository =
            mock(PlatformFeeObligationRepository.class);
    private final LatePaymentRefundRepository latePaymentRefundRepository = mock(LatePaymentRefundRepository.class);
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
    private final LatePaymentRefundService latePaymentRefundService = new LatePaymentRefundService(
            latePaymentRefundRepository, payOsClient, encryptionService, transactionManager, clock);

    {
        // TransactionTemplate chi can getTransaction() tra ve mot TransactionStatus bat ky la no se
        // tu chay callback trong cung luong - khong can DB.
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
        when(complaintFacade.applyPayoutTowardRefundDebt(any(), anyLong()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
        when(payOsClient.createPayout(any(), anyLong(), any(), any(), any(), any()))
                .thenThrow(new PayOsApiException("createPayout", "500", "PayOS tam thoi khong phan hoi"));
    }

    @Test
    void should_reuseOneIdempotencyKeyAcrossWholeCycle_when_payingOutReleasedEarnings() {
        // Nhanh tra cong cho Tasker: khoa gui PayOS la payosAttemptKey, co y thiet ke de on dinh
        // suot 6 lan thu tu dong cua MOT chu ky (xem Javadoc PaymentWithdrawRequest).
        List<Call> calls = releasePayoutCalls(MAX_ATTEMPTS);

        assertThat(calls).hasSize(MAX_ATTEMPTS);
        assertThat(distinct(calls, Call::idempotencyKey)).isEqualTo(1);
        assertThat(distinct(calls, Call::referenceId)).isEqualTo(1);
    }

    @Test
    void should_reuseStoredIdempotencyKey_when_payingOutLatePaymentRefund() {
        // Nhanh hoan tien chuyen khoan ve muon: khoa duoc sinh MOT LAN luc ghi dong hoan tien va
        // doc lai tu DB o moi lan job thu lai.
        List<Call> calls = lateRefundPayoutCalls(MAX_ATTEMPTS);

        assertThat(calls).hasSize(MAX_ATTEMPTS);
        assertThat(distinct(calls, Call::idempotencyKey)).isEqualTo(1);
        assertThat(distinct(calls, Call::referenceId)).isEqualTo(1);
    }

    @Test
    void should_generateNewIdempotencyKeyOnEveryAttempt_when_payingOutEscrowRefund() {
        // Nhanh hoan tien do huy booking: khoa duoc sinh moi o MOI lan goi
        // (PaymentFacadeImpl.payoutEscrowRefund() truyen UUID.randomUUID()), nen sau n lan thu co n
        // khoa khac nhau. referenceId van on dinh (bookingId) - do la bao dam duy nhat con lai o
        // nhanh nay. Day la mot khoang trong da biet cua ban cai hien tai, ghi lai bang so de co
        // the so sanh voi hai nhanh tren.
        List<Call> calls = escrowRefundPayoutCalls(MAX_ATTEMPTS);

        assertThat(calls).hasSize(MAX_ATTEMPTS);
        assertThat(distinct(calls, Call::idempotencyKey)).isEqualTo(MAX_ATTEMPTS);
        assertThat(distinct(calls, Call::referenceId)).isEqualTo(1);
    }

    @Test
    void should_recordDistinctKeyCountPerBranch_when_attemptCountGrows() {
        List<String> rows = new ArrayList<>();
        for (int attempts = 1; attempts <= MAX_ATTEMPTS; attempts++) {
            int release = distinct(releasePayoutCalls(attempts), Call::idempotencyKey);
            int lateRefund = distinct(lateRefundPayoutCalls(attempts), Call::idempotencyKey);
            int escrowRefund = distinct(escrowRefundPayoutCalls(attempts), Call::idempotencyKey);
            int stableReferenceIds = distinct(releasePayoutCalls(attempts), Call::referenceId)
                    + distinct(lateRefundPayoutCalls(attempts), Call::referenceId)
                    + distinct(escrowRefundPayoutCalls(attempts), Call::referenceId);
            rows.add(String.format("%d,%d,%d,%d,%d", attempts, release, lateRefund, escrowRefund,
                    stableReferenceIds));
        }
        PaperDataCsv.write("payout-idempotency-keys.csv",
                "attempts,release_keys,late_refund_keys,escrow_refund_keys,total_distinct_reference_ids", rows);

        // Hai nhanh dau giu dung 1 khoa bat ke so lan thu; nhanh thu ba tang theo so lan thu.
        // Cot cuoi luon bang 3 (moi nhanh dung 1 referenceId) - khong nhanh nao mat bao dam nay.
        assertThat(rows).contains("1,1,1,1,3");
        assertThat(rows).contains("6,1,1,6,3");
    }

    @Test
    void should_openNewCycleWithNewKey_when_taskerManuallyRetriesAfterPermanentFailure() {
        // Doi chung cho phep do tren: khoa CO Y doi khi Tasker tu bam "thu lai" sau khi da that bai
        // han - luc do la mot chu ky chi ho moi, dung mot khoa moi la dung, khong phai khiem khuyet.
        PaymentWithdrawRequest request = pendingWithdrawRequest();
        String keyOfFirstCycle = request.getPayosAttemptKey();
        request.scheduleRetry("loi", 1, FIXED_NOW.plus(Duration.ofMinutes(1)));
        request.markFailed("het so lan thu", FIXED_NOW);

        request.reopenForRetry(FIXED_NOW);

        assertThat(request.getPayosAttemptKey()).isNotEqualTo(keyOfFirstCycle);
    }

    @Test
    void should_recordAutomaticRetrySchedule_when_everyAttemptFails() {
        // Lich thu lai doc TRUC TIEP tu PayoutRetryPolicy (nguon su that duy nhat, dung chung giua
        // PaymentFacadeImpl va PaymentPayoutRetryJob) - khong lap lai hang so o day.
        List<String> rows = new ArrayList<>();
        long cumulativeMinutes = 0;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            long waitBefore = attempt == 1 ? 0 : PayoutRetryPolicy.delayAfter(attempt - 1).toMinutes();
            cumulativeMinutes += waitBefore;
            rows.add(String.format("%d,%d,%d,%s", attempt, waitBefore, cumulativeMinutes,
                    PayoutRetryPolicy.isExhausted(attempt) ? "1" : "0"));
        }
        PaperDataCsv.write("payout-retry-schedule.csv",
                "attempt,wait_minutes_before,cumulative_minutes,cycle_exhausted", rows);

        // Lan thu dau ngay lap tuc; lan thu thu 6 xay ra o phut thu 111 va la lan cuoi cua chu ky
        // tu dong - sau do tien dung lai cho den khi co nguoi can thiep.
        assertThat(rows).contains("1,0,0,0");
        assertThat(rows).contains("6,60,111,1");
    }

    /**
     * Chay {@code attempts} lan goi PayOS cua nhanh tra cong cho Tasker va tra ve tham so da gui di
     * o tung lan. Moi lan goi deu that bai (PayOsClient stub nem loi), dung nhu tinh huong PayOS
     * loi keo dai ma {@link PaymentPayoutRetryJob} phai thu lai.
     */
    private List<Call> releasePayoutCalls(int attempts) {
        clearInvocations(payOsClient);
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, POSTER_ID, TASKER_ID,
                HELD_AMOUNT, FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));

        PaymentWithdrawRequest request = pendingWithdrawRequest();
        PaymentBankAccount bankAccount = verifiedBankAccount(request.getBankAccountId());
        when(bankAccountRepository.findByIdAndAccountId(request.getBankAccountId(), TASKER_ID))
                .thenReturn(Optional.of(bankAccount));
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        // Can cho lan thu cuoi cung: het chuoi thu tu dong thi so tien duoc hoan lai vao vi truoc
        // khi danh dau that bai han (xem PaymentFacadeImpl.reverseWithdrawal()).
        when(walletRepository.findByAccountIdForUpdate(TASKER_ID)).thenReturn(Optional.of(
                PaymentWallet.createEmpty(request.getWalletId(), TASKER_ID, FIXED_NOW)));

        for (int attemptsSoFar = 0; attemptsSoFar < attempts; attemptsSoFar++) {
            facade.attemptPayout(request, TASKER_ID, attemptsSoFar);
        }
        return capturedCalls(attempts);
    }

    /** Chay {@code attempts} lan goi PayOS cua nhanh hoan tien chuyen khoan ve muon - xem {@link #releasePayoutCalls}. */
    private List<Call> lateRefundPayoutCalls(int attempts) {
        clearInvocations(payOsClient);
        UUID refundId = UUID.randomUUID();
        LatePaymentRefund refund = LatePaymentRefund.record(refundId, UUID.randomUUID(), BOOKING_ID, POSTER_ID,
                "12345678", HELD_AMOUNT, "970436", "enc".getBytes(), "NGUYEN VAN A",
                UUID.randomUUID().toString(), FIXED_NOW);
        when(latePaymentRefundRepository.findById(refundId)).thenReturn(Optional.of(refund));

        for (int attempt = 0; attempt < attempts; attempt++) {
            try {
                latePaymentRefundService.payout(refundId);
            } catch (BusinessException expected) {
                // PayOS loi -> job bat va thu lai lan quet sau. Phep do chi quan tam tham so da gui.
            }
        }
        return capturedCalls(attempts);
    }

    /** Chay {@code attempts} lan goi PayOS cua nhanh hoan tien do huy booking - xem {@link #releasePayoutCalls}. */
    private List<Call> escrowRefundPayoutCalls(int attempts) {
        clearInvocations(payOsClient);
        PaymentEscrowHold hold = PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, POSTER_ID,
                TASKER_ID, HELD_AMOUNT, FIXED_NOW.plus(Duration.ofMinutes(15)), FIXED_NOW);
        hold.markHeld("970436", "enc".getBytes(), "NGUYEN VAN A", FIXED_NOW);
        hold.markRefunded(FIXED_NOW);
        when(escrowHoldRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(hold));

        for (int attempt = 0; attempt < attempts; attempt++) {
            try {
                facade.payoutEscrowRefund(BOOKING_ID);
            } catch (BusinessException expected) {
                // PayOS loi -> EscrowRefundPayoutJob bat va thu lai lan quet sau.
            }
        }
        return capturedCalls(attempts);
    }

    /** Doc lai {@code expectedCalls} lan goi createPayout() gan nhat, lay referenceId va khoa idempotency. */
    private List<Call> capturedCalls(int expectedCalls) {
        ArgumentCaptor<String> referenceId = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> idempotencyKey = ArgumentCaptor.forClass(String.class);
        verify(payOsClient, times(expectedCalls)).createPayout(referenceId.capture(), anyLong(), any(), any(), any(),
                idempotencyKey.capture());
        List<Call> calls = new ArrayList<>();
        for (int i = 0; i < expectedCalls; i++) {
            calls.add(new Call(referenceId.getAllValues().get(i), idempotencyKey.getAllValues().get(i)));
        }
        return calls;
    }

    /** Mot yeu cau chi tra tu dong vua duoc release() tao, chua goi PayOS lan nao. */
    private PaymentWithdrawRequest pendingWithdrawRequest() {
        return PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), TASKER_ID,
                NET_AMOUNT, "release:" + BOOKING_ID, FIXED_NOW);
    }

    /** Tai khoan ngan hang da xac thuc cua Tasker - dieu kien bat buoc de attemptPayout() chay duoc. */
    private PaymentBankAccount verifiedBankAccount(UUID bankAccountId) {
        PaymentBankAccount account = PaymentBankAccount.pendingVerification(bankAccountId, TASKER_ID, "970436",
                "enc".getBytes(), "hash", "NGUYEN VAN DUC", FIXED_NOW);
        account.verify(FIXED_NOW);
        return account;
    }

    /** So gia tri phan biet cua mot truong trong danh sach lan goi. */
    private int distinct(List<Call> calls, java.util.function.Function<Call, String> field) {
        return new HashSet<>(calls.stream().map(field).toList()).size();
    }

    /**
     * Tham so nhan dien mot lenh chi ma he thong gui cho PayOS trong mot lan goi.
     *
     * @param referenceId ma tham chieu trong than request
     * @param idempotencyKey gia tri header x-idempotency-key
     */
    private record Call(String referenceId, String idempotencyKey) {
    }
}
