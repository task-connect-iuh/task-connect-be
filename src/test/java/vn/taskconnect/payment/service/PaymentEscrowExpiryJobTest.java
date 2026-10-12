package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;

/**
 * Unit test (mock, khong DB) cho PaymentEscrowExpiryJob - bao phu dung cac tinh huong nguoi dung
 * yeu cau kiem chung sau Checkpoint 4 (xem docs/PROGRESS-PAYMENT-MODULE.md): doi soat PayOS
 * truoc khi ket luan that bai (PAID/NOT_PAID/khong phan hoi duoc), va xung dot optimistic lock
 * voi webhook den dung luc job dang quet.
 */
class PaymentEscrowExpiryJobTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final String ORDER_CODE = "123456";

    private final PaymentEscrowHoldRepository escrowHoldRepository = mock(PaymentEscrowHoldRepository.class);
    private final PayOsClient payOsClient = mock(PayOsClient.class);
    private final OutboxPublisher outboxPublisher = mock(OutboxPublisher.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentEscrowExpiryJob job = new PaymentEscrowExpiryJob(escrowHoldRepository, payOsClient,
            outboxPublisher, transactionManager, clock);

    @Test
    void should_markFailedDirectly_when_payosOrderCodeNeverAttached() {
        // PayOS tao link that bai ngay tu dau (requestCheckoutLink loi) - khong co gi de doi
        // soat, khong co tien nao da chuyen, an toan FAILED thang khong can hoi PayOS.
        PaymentEscrowHold hold = pendingHoldWithoutOrderCode();
        stubTransactionTemplate();
        stubExpiredScan(hold);
        when(escrowHoldRepository.findById(hold.getId())).thenReturn(Optional.of(hold));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        job.sweepExpiredHolds();

        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.FAILED);
        verify(payOsClient, never()).getPaymentLinkByOrderCode(anyLong());
        verify(outboxPublisher).publish(eq("ESCROW_HOLD"), eq(hold.getId()), eq("PaymentFailed"), any());
    }

    @Test
    void should_markHeld_when_payosReconciliationShowsAlreadyPaidButWebhookNeverArrived() {
        // "Poster da thanh toan nhung webhook den muon" - PayOS da bao PAID that su, phai "cuu"
        // thanh HELD, KHONG duoc huy oan booking da thanh toan chi vi het thoi han cho webhook.
        PaymentEscrowHold hold = pendingHoldWithOrderCode();
        stubTransactionTemplate();
        stubExpiredScan(hold);
        when(escrowHoldRepository.findById(hold.getId())).thenReturn(Optional.of(hold));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(payOsClient.getPaymentLinkByOrderCode(Long.parseLong(ORDER_CODE))).thenReturn(paymentLink("PAID"));

        job.sweepExpiredHolds();

        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.HELD);
        verify(outboxPublisher).publish(eq("ESCROW_HOLD"), eq(hold.getId()), eq("PaymentHeld"), any());
    }

    @Test
    void should_markFailed_when_payosReconciliationConfirmsNotPaid() {
        PaymentEscrowHold hold = pendingHoldWithOrderCode();
        stubTransactionTemplate();
        stubExpiredScan(hold);
        when(escrowHoldRepository.findById(hold.getId())).thenReturn(Optional.of(hold));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(payOsClient.getPaymentLinkByOrderCode(Long.parseLong(ORDER_CODE))).thenReturn(paymentLink("CANCELLED"));

        job.sweepExpiredHolds();

        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.FAILED);
        verify(outboxPublisher).publish(eq("ESCROW_HOLD"), eq(hold.getId()), eq("PaymentFailed"), any());
    }

    @Test
    void should_leavePending_when_payosUnreachableDuringReconciliation() {
        // PayOS khong phan hoi duoc (mang loi/timeout) - KHONG duoc tu doan la that bai. Giu
        // nguyen PENDING, thu lai lan quet sau.
        PaymentEscrowHold hold = pendingHoldWithOrderCode();
        stubExpiredScan(hold);
        when(payOsClient.getPaymentLinkByOrderCode(Long.parseLong(ORDER_CODE)))
                .thenThrow(new PayOsApiException("getPaymentLinkByOrderCode", "timeout", "khong ket noi duoc"));

        job.sweepExpiredHolds();

        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.PENDING);
        verify(escrowHoldRepository, never()).saveAndFlush(any());
        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_skipSilently_when_webhookAlreadyHeldThisRowConcurrently() {
        // Webhook thanh cong va commit HELD dung luc job doc xong danh sach (hold o bien da PENDING
        // nhung hang that trong DB da doi version) - saveAndFlush() nem OptimisticLockingFailureException,
        // job phai BO QUA (coi nhu ben kia xu ly dung), KHONG duoc nem tiep (khac voi webhook, vi
        // webhook la noi "tien ve that", can alert; job het han thi khong).
        PaymentEscrowHold hold = pendingHoldWithOrderCode();
        stubTransactionTemplate();
        stubExpiredScan(hold);
        when(escrowHoldRepository.findById(hold.getId())).thenReturn(Optional.of(hold));
        when(payOsClient.getPaymentLinkByOrderCode(Long.parseLong(ORDER_CODE))).thenReturn(paymentLink("CANCELLED"));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenThrow(new OptimisticLockingFailureException("version conflict"));

        job.sweepExpiredHolds();

        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    private void stubExpiredScan(PaymentEscrowHold hold) {
        when(escrowHoldRepository.findByStatusAndExpiresAtBefore(EscrowHoldStatus.PENDING, FIXED_NOW))
                .thenReturn(List.of(hold));
    }

    @SuppressWarnings("unchecked")
    private void stubTransactionTemplate() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
    }

    private PaymentEscrowHold pendingHoldWithoutOrderCode() {
        return PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, UUID.randomUUID(), UUID.randomUUID(),
                500_000L, FIXED_NOW.minusSeconds(60), FIXED_NOW.minusSeconds(900));
    }

    private PaymentEscrowHold pendingHoldWithOrderCode() {
        PaymentEscrowHold hold = pendingHoldWithoutOrderCode();
        hold.attachCheckoutUrl(ORDER_CODE, "https://pay.payos.vn/web/abc", FIXED_NOW.minusSeconds(900));
        return hold;
    }

    private PayOsClient.PaymentLink paymentLink(String status) {
        return new PayOsClient.PaymentLink(null, null, null, 500_000L, null, Long.parseLong(ORDER_CODE), null, null,
                status, null, null, null);
    }
}
