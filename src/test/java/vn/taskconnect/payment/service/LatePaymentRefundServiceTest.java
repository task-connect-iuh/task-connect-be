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
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.entity.LatePaymentRefund;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.LatePaymentRefundRepository;

/**
 * Unit test (mock, khong DB) cho LatePaymentRefundService - khoan tien Poster chuyen khoan VE MUON
 * sau khi escrow hold da FAILED, phai hoan 100% ve tai khoan nguon (xem V140 va Javadoc
 * PaymentWebhookService.handleLatePayment()). Trong tam la TINH IDEMPOTENT: job quet lai moi phut
 * nen moi bao dam "khong chi ho 2 lan cho cung 1 khoan" phai duoc khoa bang test, day la tien that
 * cua nguoi dung.
 */
class LatePaymentRefundServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-14T10:00:00Z");
    private static final UUID REFUND_ID = UUID.randomUUID();
    private static final UUID HOLD_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final String IDEMPOTENCY_KEY = "7f1c2a90-late-refund-key";

    private final LatePaymentRefundRepository refundRepository = mock(LatePaymentRefundRepository.class);
    private final PayOsClient payOsClient = mock(PayOsClient.class);
    private final AesEncryptionService encryptionService = mock(AesEncryptionService.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final LatePaymentRefundService service = new LatePaymentRefundService(refundRepository, payOsClient,
            encryptionService, transactionManager, clock);

    {
        // TransactionTemplate that (khong mock) - stub getTransaction() de callback duoc chay,
        // giong cach PaymentFacadeImplTest lam cho attemptPayout().
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(mock(TransactionStatus.class));
        when(encryptionService.decrypt(any())).thenReturn("0123456789");
    }

    @Test
    void should_payoutFullAmountToSourceAccountAndMarkRefunded_when_payoutCalledOnOutstandingRefund() {
        LatePaymentRefund refund = outstandingRefund(500_000L);
        when(refundRepository.findById(REFUND_ID)).thenReturn(Optional.of(refund));
        when(payOsClient.createPayout(any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new PayOsClient.Payout("payout-1", REFUND_ID.toString(), null, "SUCCEEDED", null));

        service.payout(REFUND_ID);

        // Hoan DUNG so da nhan, 100%, KHONG tru phi nen tang: day khong phai 1 giao dich dich vu
        // ma la tien he thong dang giu nham (xem header V140).
        verify(payOsClient).createPayout(eq(REFUND_ID.toString()), eq(500_000L), any(), eq("970436"),
                eq("0123456789"), eq(IDEMPOTENCY_KEY));
        assertThat(refund.getPayosPayoutId()).isEqualTo("payout-1");
        assertThat(refund.getRefundedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void should_notCallPayOsAgain_when_refundAlreadyPaidOut() {
        LatePaymentRefund refund = outstandingRefund(500_000L);
        refund.markRefunded("payout-1", FIXED_NOW);
        when(refundRepository.findById(REFUND_ID)).thenReturn(Optional.of(refund));

        service.payout(REFUND_ID);

        verify(payOsClient, never()).createPayout(any(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void should_doNothing_when_refundRowDisappeared() {
        when(refundRepository.findById(REFUND_ID)).thenReturn(Optional.empty());

        service.payout(REFUND_ID);

        verify(payOsClient, never()).createPayout(any(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void should_reuseSameIdempotencyKey_when_payoutRetriedAfterPayOsFailure() {
        // Dieu BAT BUOC phai dung: lan goi dau mat mang (khong biet lenh da vao PayOS hay chua),
        // lan quet sau goi lai VOI DUNG idempotencyKey da luu trong bang - nho vay PayOS tu chan
        // chi ho lan 2. Neu sinh key moi moi lan (loi cua payoutEscrowRefund() hien tai) thi
        // retry = chi ho 2 lan = mat tien that.
        LatePaymentRefund refund = outstandingRefund(500_000L);
        when(refundRepository.findById(REFUND_ID)).thenReturn(Optional.of(refund));
        when(payOsClient.createPayout(any(), anyLong(), any(), any(), any(), any()))
                .thenThrow(new PayOsApiException("createPayout", "01", "timeout"))
                .thenReturn(new PayOsClient.Payout("payout-1", REFUND_ID.toString(), null, "SUCCEEDED", null));

        assertThatThrownBy(() -> service.payout(REFUND_ID))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.PAYOS_UNAVAILABLE);
        // Lan that bai co ghi lai dau vet de doi soat, nhung KHONG chuyen dong nay sang trang thai
        // "bo cuoc" - job van phai thu lai.
        assertThat(refund.getAttemptCount()).isEqualTo(1);
        assertThat(refund.getLastError()).contains("timeout");
        assertThat(refund.getPayosPayoutId()).isNull();

        service.payout(REFUND_ID);

        verify(payOsClient, times(2)).createPayout(any(), anyLong(), any(), any(), any(),
                eq(IDEMPOTENCY_KEY));
        assertThat(refund.getPayosPayoutId()).isEqualTo("payout-1");
    }

    /** Khoan hoan tien ve muon chua chi ho (payosPayoutId null) - fixture chung cho cac test tren. */
    private LatePaymentRefund outstandingRefund(long amount) {
        return LatePaymentRefund.record(REFUND_ID, HOLD_ID, BOOKING_ID, POSTER_ID, "123456", amount, "970436",
                new byte[] { 1, 2, 3 }, "NGUYEN VAN A", IDEMPOTENCY_KEY, FIXED_NOW);
    }
}
