package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.entity.PaymentWallet;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentWalletRepository;
import vn.taskconnect.payment.repository.PaymentWalletTransactionRepository;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;

/**
 * Unit test (mock, khong DB) cho PaymentWithdrawReconciliationJob - cung tinh than voi
 * PaymentEscrowExpiryJobTest: doi soat PayOS truoc khi ket luan (PAID/tu choi/khong phan hoi
 * duoc), khong tu doan khi PayOS tam thoi khong truy cap duoc.
 */
class PaymentWithdrawReconciliationJobTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    private final PaymentWithdrawRequestRepository withdrawRequestRepository = mock(
            PaymentWithdrawRequestRepository.class);
    private final PaymentWalletRepository walletRepository = mock(PaymentWalletRepository.class);
    private final PaymentWalletTransactionRepository transactionRepository = mock(
            PaymentWalletTransactionRepository.class);
    private final PayOsClient payOsClient = mock(PayOsClient.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentWithdrawReconciliationJob job = new PaymentWithdrawReconciliationJob(
            withdrawRequestRepository, walletRepository, transactionRepository, payOsClient, transactionManager,
            clock);

    @Test
    void should_markCompleted_when_payosConfirmsPayoutCompleted() {
        PaymentWithdrawRequest request = processingRequest(100_000L);
        stubTransactionTemplate();
        when(withdrawRequestRepository.findByStatus(WithdrawRequestStatus.PROCESSING)).thenReturn(List.of(request));
        when(payOsClient.getPayout(request.getPayosPayoutId()))
                .thenReturn(new PayOsClient.Payout(request.getPayosPayoutId(), null, null, "COMPLETED", null));
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));

        job.reconcileProcessing();

        assertThat(request.getStatus()).isEqualTo(WithdrawRequestStatus.COMPLETED);
        verify(walletRepository, never()).findByAccountIdForUpdate(any());
        verify(transactionRepository).save(any());
    }

    @Test
    void should_reverseBalanceAndMarkFailed_when_payosRejectsPayout() {
        PaymentWithdrawRequest request = processingRequest(100_000L);
        stubTransactionTemplate();
        when(withdrawRequestRepository.findByStatus(WithdrawRequestStatus.PROCESSING)).thenReturn(List.of(request));
        when(payOsClient.getPayout(request.getPayosPayoutId()))
                .thenReturn(new PayOsClient.Payout(request.getPayosPayoutId(), null, null, "REJECTED", null));
        when(withdrawRequestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        PaymentWallet wallet = PaymentWallet.createEmpty(UUID.randomUUID(), ACCOUNT_ID, FIXED_NOW);
        when(walletRepository.findByAccountIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(wallet));

        job.reconcileProcessing();

        assertThat(request.getStatus()).isEqualTo(WithdrawRequestStatus.FAILED);
        assertThat(wallet.getBalance()).isEqualTo(100_000L);
    }

    @Test
    void should_leaveProcessing_when_payosUnreachable() {
        PaymentWithdrawRequest request = processingRequest(100_000L);
        when(withdrawRequestRepository.findByStatus(WithdrawRequestStatus.PROCESSING)).thenReturn(List.of(request));
        when(payOsClient.getPayout(request.getPayosPayoutId()))
                .thenThrow(new PayOsApiException("getPayout", "timeout", "khong ket noi duoc"));

        job.reconcileProcessing();

        assertThat(request.getStatus()).isEqualTo(WithdrawRequestStatus.PROCESSING);
        verify(withdrawRequestRepository, never()).findById(any());
    }

    @Test
    void should_leaveProcessing_when_payosReportsIntermediateState() {
        PaymentWithdrawRequest request = processingRequest(100_000L);
        when(withdrawRequestRepository.findByStatus(WithdrawRequestStatus.PROCESSING)).thenReturn(List.of(request));
        when(payOsClient.getPayout(request.getPayosPayoutId()))
                .thenReturn(new PayOsClient.Payout(request.getPayosPayoutId(), null, null, "SUBMITTED", null));

        job.reconcileProcessing();

        assertThat(request.getStatus()).isEqualTo(WithdrawRequestStatus.PROCESSING);
        verify(withdrawRequestRepository, never()).findById(any());
    }

    private PaymentWithdrawRequest processingRequest(long amount) {
        PaymentWithdrawRequest request = PaymentWithdrawRequest.pending(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), ACCOUNT_ID, amount, "idem-1", FIXED_NOW);
        request.markProcessing("payout-1", FIXED_NOW);
        return request;
    }

    @SuppressWarnings("unchecked")
    private void stubTransactionTemplate() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
    }
}
