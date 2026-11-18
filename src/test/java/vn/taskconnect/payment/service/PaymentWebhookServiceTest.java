package vn.taskconnect.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.entity.LatePaymentRefund;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.entity.PaymentWebhookEvent;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.LatePaymentRefundRepository;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWebhookEventRepository;
import vn.taskconnect.payment.repository.PlatformFeeObligationRepository;

/**
 * Unit test (mock, khong DB) cho PaymentWebhookService - bao phu cac tinh huong canh tranh/gia
 * mao nguoi dung yeu cau kiem chung sau Checkpoint 4 (xem docs/PROGRESS-PAYMENT-MODULE.md):
 * chu ky sai, so tien khong khop, webhook gui lai (dedupe ca qua existsBy va qua UNIQUE
 * constraint khi 2 request toi gan dong thoi), va xung dot optimistic lock voi job het han.
 */
class PaymentWebhookServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final String ORDER_CODE = "123456";

    private final PaymentEscrowHoldRepository escrowHoldRepository = mock(PaymentEscrowHoldRepository.class);
    private final LatePaymentRefundRepository latePaymentRefundRepository = mock(LatePaymentRefundRepository.class);
    private final PaymentEscrowTopupRepository escrowTopupRepository = mock(PaymentEscrowTopupRepository.class);
    private final PlatformFeeObligationRepository feeObligationRepository = mock(PlatformFeeObligationRepository.class);
    private final PaymentWebhookEventRepository webhookEventRepository = mock(PaymentWebhookEventRepository.class);
    private final PayOsClient payOsClient = mock(PayOsClient.class);
    private final AesEncryptionService encryptionService = mock(AesEncryptionService.class);
    private final OutboxPublisher outboxPublisher = mock(OutboxPublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ComplaintFacade complaintFacade = mock(ComplaintFacade.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final PaymentWebhookService service = new PaymentWebhookService(escrowHoldRepository,
            latePaymentRefundRepository, escrowTopupRepository, feeObligationRepository, webhookEventRepository,
            payOsClient, encryptionService, outboxPublisher, objectMapper, complaintFacade, clock);

    @Test
    void should_rejectSignature_when_signatureInvalid() {
        when(payOsClient.verifyWebhookSignature(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.handlePaymentRequestWebhook(payload(500_000L)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_WEBHOOK_SIGNATURE);
        verify(webhookEventRepository, never()).saveAndFlush(any());
        verify(escrowHoldRepository, never()).findByPayosOrderCode(any());
    }

    @Test
    void should_skipSilently_when_webhookAlreadySeenByExistsCheck() {
        when(payOsClient.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(webhookEventRepository.existsByProviderAndOrderCodeAndPayloadHash(eq("PAYOS"), eq(ORDER_CODE), any()))
                .thenReturn(true);

        service.handlePaymentRequestWebhook(payload(500_000L));

        verify(webhookEventRepository, never()).saveAndFlush(any());
        verify(escrowHoldRepository, never()).findByPayosOrderCode(any());
    }

    @Test
    void should_skipSilently_when_duplicateWebhookRacesPastExistsCheckAndLosesUniqueConstraint() {
        // Hai webhook trung noi dung toi gan dong thoi: ca hai existsBy...() deu tra false (chua
        // commit kip), nhung CHI 1 saveAndFlush() thanh cong - ben thua phai nhan duoc
        // DataIntegrityViolationException TU DB (khong phai gia dinh), day la dieu bat buoc test.
        when(payOsClient.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(webhookEventRepository.existsByProviderAndOrderCodeAndPayloadHash(any(), any(), any())).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(PaymentWebhookEvent.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        service.handlePaymentRequestWebhook(payload(500_000L));

        verify(escrowHoldRepository, never()).findByPayosOrderCode(any());
        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_skipSilently_when_noMatchingEscrowHoldOrTopupForOrderCode() {
        when(payOsClient.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(webhookEventRepository.existsByProviderAndOrderCodeAndPayloadHash(any(), any(), any())).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(PaymentWebhookEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(escrowHoldRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.empty());
        when(escrowTopupRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.empty());

        service.handlePaymentRequestWebhook(payload(500_000L));

        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_skipSilently_when_holdAlreadyNotPending() {
        PaymentEscrowHold hold = pendingHold(500_000L);
        hold.markHeld(null, null, null, FIXED_NOW);
        stubDedupeAndLookup(hold);

        service.handlePaymentRequestWebhook(payload(500_000L));

        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_rejectAmountMismatch_when_webhookAmountDiffersFromHeldAmount() {
        PaymentEscrowHold hold = pendingHold(500_000L);
        stubDedupeAndLookup(hold);

        assertThatThrownBy(() -> service.handlePaymentRequestWebhook(payload(499_000L)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WEBHOOK_AMOUNT_MISMATCH);
        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.PENDING);
        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_markHeldAndPublishOutbox_when_webhookValidAndAmountMatches() {
        PaymentEscrowHold hold = pendingHold(500_000L);
        stubDedupeAndLookup(hold);

        service.handlePaymentRequestWebhook(payload(500_000L));

        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.HELD);
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(outboxPublisher).publish(eq("ESCROW_HOLD"), eq(hold.getId()), eventTypeCaptor.capture(), any());
        assertThat(eventTypeCaptor.getValue()).isEqualTo("PaymentHeld");
    }

    @Test
    void should_recordLateRefund_when_moneyArrivesAfterHoldAlreadyFailed() {
        // Duong MAT TIEN cu (bao cao nguoi dung 2026-11-14): hold da FAILED vi het han, Poster van
        // chuyen khoan. Truoc day webhook return im lang - tien nam o tai khoan thu ho, khong ban
        // ghi nao. Nay PHAI ghi 1 dong payment_late_payment_refunds de LatePaymentRefundJob hoan ve.
        PaymentEscrowHold hold = failedHold(500_000L);
        stubDedupeAndLookup(hold);
        when(encryptionService.encrypt("0123456789")).thenReturn(new byte[] { 1, 2, 3 });

        service.handlePaymentRequestWebhook(payload(500_000L));

        ArgumentCaptor<LatePaymentRefund> captor = ArgumentCaptor.forClass(LatePaymentRefund.class);
        verify(latePaymentRefundRepository).save(captor.capture());
        LatePaymentRefund saved = captor.getValue();
        assertThat(saved.getEscrowHoldId()).isEqualTo(hold.getId());
        assertThat(saved.getBookingId()).isEqualTo(BOOKING_ID);
        assertThat(saved.getPayosOrderCode()).isEqualTo(ORDER_CODE);
        assertThat(saved.getAmount()).isEqualTo(500_000L);
        assertThat(saved.getPayerBankBin()).isEqualTo("970436");
        assertThat(saved.getPayerAccountNumberEnc()).isEqualTo(new byte[] { 1, 2, 3 });
        assertThat(saved.getIdempotencyKey()).isNotBlank();
        assertThat(saved.getPayosPayoutId()).isNull();
        // Hold GIU NGUYEN FAILED - lan giu tien do da chet ve mat nghiep vu, booking da bi huy,
        // khong duoc "hoi sinh" bang tien ve muon.
        assertThat(hold.getStatus()).isEqualTo(EscrowHoldStatus.FAILED);
        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_refundActualAmount_when_lateMoneyDiffersFromHeldAmount() {
        // Nhanh tien ve muon CO Y khong nem WEBHOOK_AMOUNT_MISMATCH (khac nhanh PENDING): nem loi
        // chi lam PayOS retry mai ma van khong ai hoan tien. Hoan dung so THAT da nhan.
        PaymentEscrowHold hold = failedHold(500_000L);
        stubDedupeAndLookup(hold);
        when(encryptionService.encrypt("0123456789")).thenReturn(new byte[] { 9 });

        service.handlePaymentRequestWebhook(payload(300_000L));

        ArgumentCaptor<LatePaymentRefund> captor = ArgumentCaptor.forClass(LatePaymentRefund.class);
        verify(latePaymentRefundRepository).save(captor.capture());
        assertThat(captor.getValue().getAmount()).isEqualTo(300_000L);
    }

    @Test
    void should_notRecordLateRefund_when_payosDidNotSendPayerAccount() {
        // Khong co tai khoan nguon thi khong the hoan tu dong - chi log.error cho Admin doi soat
        // tay, TUYET DOI khong ghi 1 dong hoan tien thieu du lieu roi de job quay vong vinh vien.
        PaymentEscrowHold hold = failedHold(500_000L);
        stubDedupeAndLookup(hold);
        Map<String, Object> raw = payload(500_000L);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) raw.get("data");
        data.remove("counterAccountBankId");
        data.remove("counterAccountNumber");

        service.handlePaymentRequestWebhook(raw);

        verify(latePaymentRefundRepository, never()).save(any());
    }

    @Test
    void should_notRecordLateRefund_when_sameOrderCodeAlreadyRecorded() {
        // PayOS gui lai webhook voi payload khac di chut (vuot qua dedupe payloadHash) - khong duoc
        // tao dong hoan tien thu 2 cho cung 1 khoan tien.
        PaymentEscrowHold hold = failedHold(500_000L);
        stubDedupeAndLookup(hold);
        when(latePaymentRefundRepository.findByPayosOrderCode(ORDER_CODE))
                .thenReturn(Optional.of(LatePaymentRefund.record(UUID.randomUUID(), hold.getId(), BOOKING_ID,
                        UUID.randomUUID(), ORDER_CODE, 500_000L, "970436", new byte[] { 1 }, "NGUYEN VAN A",
                        "key", FIXED_NOW)));

        service.handlePaymentRequestWebhook(payload(500_000L));

        verify(latePaymentRefundRepository, never()).save(any());
    }

    @Test
    void should_notRecordLateRefund_when_holdAlreadyHeld() {
        // HELD/RELEASED/REFUNDED khong phai tien moi - khong ghi gi (chi log.warn de con dau vet).
        PaymentEscrowHold hold = pendingHold(500_000L);
        hold.markHeld("970436", new byte[] { 1 }, "NGUYEN VAN A", FIXED_NOW);
        stubDedupeAndLookup(hold);

        service.handlePaymentRequestWebhook(payload(500_000L));

        verify(latePaymentRefundRepository, never()).save(any());
        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void should_rethrow_when_expiryJobWonOptimisticLockRaceJustBeforeWebhookCommits() {
        // Timeout chay dung luc webhook toi: job da chuyen hang nay sang FAILED va tang version
        // truoc khi webhook kip saveAndFlush() markHeld() cua minh - Hibernate nem
        // OptimisticLockingFailureException. Webhook PHAI nem lai (khong duoc nuot im lang) de co
        // log/alert, vi tien da ve that ma hang lai bi FAILED oan.
        PaymentEscrowHold hold = pendingHold(500_000L);
        stubDedupeAndLookup(hold);
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenThrow(new OptimisticLockingFailureException("version conflict"));

        assertThatThrownBy(() -> service.handlePaymentRequestWebhook(payload(500_000L)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void should_markTopupPaidAndIncreaseHeldAmount_when_topupWebhookValidAndAmountMatches() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, UUID.randomUUID(),
                UUID.randomUUID(), 500_000L, FIXED_NOW);
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L, FIXED_NOW, FIXED_NOW);
        stubDedupeOnly();
        when(escrowHoldRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.empty());
        when(escrowTopupRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.of(topup));
        when(escrowHoldRepository.findById(hold.getId())).thenReturn(Optional.of(hold));
        when(escrowTopupRepository.saveAndFlush(any(PaymentEscrowTopup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.handlePaymentRequestWebhook(payload(220_000L));

        assertThat(topup.getStatus()).isEqualTo(EscrowTopupStatus.PAID);
        assertThat(hold.getHeldAmount()).isEqualTo(720_000L);
    }

    @Test
    void should_rejectAmountMismatch_when_topupWebhookAmountDiffersFromDeltaAmount() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, UUID.randomUUID(),
                UUID.randomUUID(), 500_000L, FIXED_NOW);
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L, FIXED_NOW, FIXED_NOW);
        stubDedupeOnly();
        when(escrowHoldRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.empty());
        when(escrowTopupRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.of(topup));

        assertThatThrownBy(() -> service.handlePaymentRequestWebhook(payload(199_000L)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.WEBHOOK_AMOUNT_MISMATCH);
        assertThat(topup.getStatus()).isEqualTo(EscrowTopupStatus.PENDING);
        assertThat(hold.getHeldAmount()).isEqualTo(500_000L);
    }

    @Test
    void should_skipSilently_when_topupAlreadyPaid() {
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, UUID.randomUUID(),
                UUID.randomUUID(), 720_000L, FIXED_NOW);
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L, FIXED_NOW, FIXED_NOW);
        topup.markPaid(FIXED_NOW);
        stubDedupeOnly();
        when(escrowHoldRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.empty());
        when(escrowTopupRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.of(topup));

        service.handlePaymentRequestWebhook(payload(220_000L));

        assertThat(hold.getHeldAmount()).isEqualTo(720_000L);
        verify(escrowHoldRepository, never()).saveAndFlush(any());
    }

    @Test
    void should_rethrow_when_holdVersionConflictsWhileMarkingTopupPaid() {
        // Cuc hiem nhung van phai bao ve: hold bi ghi dong thoi boi 1 nguon khac ngay luc webhook
        // topup dang cong them held_amount - tien da ve that, khong duoc nuot loi im lang.
        PaymentEscrowHold hold = PaymentEscrowHold.open(UUID.randomUUID(), BOOKING_ID, UUID.randomUUID(),
                UUID.randomUUID(), 500_000L, FIXED_NOW);
        PaymentEscrowTopup topup = PaymentEscrowTopup.pending(UUID.randomUUID(), hold.getId(), 220_000L, FIXED_NOW, FIXED_NOW);
        stubDedupeOnly();
        when(escrowHoldRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.empty());
        when(escrowTopupRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.of(topup));
        when(escrowHoldRepository.findById(hold.getId())).thenReturn(Optional.of(hold));
        when(escrowTopupRepository.saveAndFlush(any(PaymentEscrowTopup.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenThrow(new OptimisticLockingFailureException("version conflict"));

        assertThatThrownBy(() -> service.handlePaymentRequestWebhook(payload(220_000L)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    /** Dedupe thanh cong (webhook moi), KHONG stub lookup hold/topup - dung cho cac test tu chon nhanh topup. */
    private void stubDedupeOnly() {
        when(payOsClient.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(webhookEventRepository.existsByProviderAndOrderCodeAndPayloadHash(any(), any(), any())).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(PaymentWebhookEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private PaymentEscrowHold pendingHold(long heldAmount) {
        return PaymentEscrowHold.pendingPayment(UUID.randomUUID(), BOOKING_ID, UUID.randomUUID(), UUID.randomUUID(),
                heldAmount, FIXED_NOW.plusSeconds(900), FIXED_NOW);
    }

    /**
     * Hang giu tien da FAILED vi het han 15 phut, CO payosOrderCode (khac pendingHold(): nhanh tien
     * ve muon lay chinh order code nay lam khoa chong trung nen test phai gan that).
     */
    private PaymentEscrowHold failedHold(long heldAmount) {
        PaymentEscrowHold hold = pendingHold(heldAmount);
        hold.attachCheckoutUrl(ORDER_CODE, "https://pay.payos.vn/web/" + ORDER_CODE, FIXED_NOW);
        hold.markFailed(FIXED_NOW);
        return hold;
    }

    private void stubDedupeAndLookup(PaymentEscrowHold hold) {
        when(payOsClient.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(webhookEventRepository.existsByProviderAndOrderCodeAndPayloadHash(any(), any(), any())).thenReturn(false);
        when(webhookEventRepository.saveAndFlush(any(PaymentWebhookEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(escrowHoldRepository.findByPayosOrderCode(ORDER_CODE)).thenReturn(Optional.of(hold));
        when(escrowHoldRepository.saveAndFlush(any(PaymentEscrowHold.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Map<String, Object> payload(long amount) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderCode", ORDER_CODE);
        data.put("amount", amount);
        data.put("counterAccountBankId", "970436");
        data.put("counterAccountNumber", "0123456789");
        data.put("counterAccountName", "NGUYEN VAN A");
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("code", "00");
        raw.put("desc", "success");
        raw.put("success", true);
        raw.put("data", data);
        raw.put("signature", "fake-signature-mocked-away");
        return raw;
    }
}
