package vn.taskconnect.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.complaint.api.RefundObligationStatus;
import vn.taskconnect.complaint.api.dto.RefundObligationSummary;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;
import vn.taskconnect.payment.entity.LatePaymentRefund;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.entity.PaymentWebhookEvent;
import vn.taskconnect.payment.entity.PlatformFeeObligation;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.infrastructure.PaymentHeldEventPayload;
import vn.taskconnect.payment.repository.LatePaymentRefundRepository;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;
import vn.taskconnect.payment.repository.PaymentWebhookEventRepository;
import vn.taskconnect.payment.repository.PlatformFeeObligationRepository;

/**
 * Xu ly webhook PayOS kenh THU HO (POST /payment/webhooks/payos, xem controller) - theo DUNG thu
 * tu bat buoc cua .claude/rules/14-payment-escrow.md muc "Tich hop Sepay" (ap dung tuong tu cho
 * PayOS): (1) xac thuc chu ky TRUOC, (2) kiem tra trung lap qua payment_webhook_events, (3) chi
 * sau 2 buoc do moi duoc doi so du/trang thai. Payload webhook co dang {@code {code, desc,
 * success, data: {...}, signature}} (xem PayOsClient.verifyWebhookSignature).
 */
@Service
public class PaymentWebhookService {

    private static final Logger log = LoggerFactory.getLogger(PaymentWebhookService.class);

    private static final String PROVIDER = "PAYOS";

    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final LatePaymentRefundRepository latePaymentRefundRepository;
    private final PaymentEscrowTopupRepository escrowTopupRepository;
    private final PlatformFeeObligationRepository feeObligationRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final PayOsClient payOsClient;
    private final AesEncryptionService encryptionService;
    private final OutboxPublisher outboxPublisher;
    private final ObjectMapper objectMapper;
    private final ComplaintFacade complaintFacade;
    private final Clock clock;

    public PaymentWebhookService(PaymentEscrowHoldRepository escrowHoldRepository,
            LatePaymentRefundRepository latePaymentRefundRepository,
            PaymentEscrowTopupRepository escrowTopupRepository,
            PlatformFeeObligationRepository feeObligationRepository,
            PaymentWebhookEventRepository webhookEventRepository, PayOsClient payOsClient,
            AesEncryptionService encryptionService, OutboxPublisher outboxPublisher, ObjectMapper objectMapper,
            ComplaintFacade complaintFacade, Clock clock) {
        this.escrowHoldRepository = escrowHoldRepository;
        this.latePaymentRefundRepository = latePaymentRefundRepository;
        this.escrowTopupRepository = escrowTopupRepository;
        this.feeObligationRepository = feeObligationRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.payOsClient = payOsClient;
        this.encryptionService = encryptionService;
        this.outboxPublisher = outboxPublisher;
        this.objectMapper = objectMapper;
        this.complaintFacade = complaintFacade;
        this.clock = clock;
    }

    /**
     * Xu ly 1 webhook thu ho - xem Javadoc class ve thu tu bat buoc. Bo qua im lang (khong nem
     * loi) neu: da xu ly roi (dedupe - ke ca truong hop dedupe do RACE voi 1 webhook trung lap
     * den gan nhu dong thoi, bat DataIntegrityViolationException tu UNIQUE constraint that su o
     * payment_webhook_events thay vi chi dua vao existsBy... truoc do, vi existsBy...+save() la
     * TOCTOU, khong du neu 2 request trung lap toi THAT dong thoi), khong tim thay escrow hold
     * tuong ung (vd webhook test cua PayOS luc xac nhan URL), hoac hold khong con PENDING (da
     * HELD tu webhook truoc do, HOAC vua bi PaymentEscrowExpiryJob xu ly xong trong luc webhook
     * nay dang chay - bat OptimisticLockingFailureException tu cot version, coi nhu da duoc ben
     * kia xu ly dung, KHONG duoc nem tiep). Nem BusinessException(PAY-401-INVALID_WEBHOOK_SIGNATURE)
     * neu chu ky sai - day la loi bao mat, PHAI tu choi ro rang, khong duoc bo qua im lang.
     */
    @Transactional
    @SuppressWarnings("unchecked")
    public void handlePaymentRequestWebhook(Map<String, Object> rawPayload) {
        Object dataObject = rawPayload.get("data");
        if (!(dataObject instanceof Map)) {
            return;
        }
        Map<String, Object> data = (Map<String, Object>) dataObject;
        String signature = String.valueOf(rawPayload.get("signature"));
        if (!payOsClient.verifyWebhookSignature(data, signature)) {
            throw new BusinessException(ErrorCode.INVALID_WEBHOOK_SIGNATURE);
        }

        String orderCode = String.valueOf(data.get("orderCode"));
        String payloadHash = sha256(canonicalJson(data));
        if (webhookEventRepository.existsByProviderAndOrderCodeAndPayloadHash(PROVIDER, orderCode, payloadHash)) {
            return;
        }
        try {
            webhookEventRepository.saveAndFlush(PaymentWebhookEvent.payos(UUID.randomUUID(), orderCode, payloadHash,
                    clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Webhook trung lap toi dong thoi, ben kia thang UNIQUE constraint truoc - coi nhu da xu ly, dung lai.
            return;
        }

        boolean success = Boolean.TRUE.equals(rawPayload.get("success")) || "00".equals(rawPayload.get("code"));
        if (!success) {
            return;
        }
        long webhookAmount = toLong(data.get("amount"));
        // 1 orderCode PayOS chi thuoc DUNG 1 trong 3 loai - giu tien lan dau (payment_escrow_holds),
        // nap them chi phi phat sinh (payment_escrow_topups), HOAC nop phi nen tang luong tien mat
        // (payment_platform_fee_obligations) - UNIQUE(payos_order_code) rieng tren moi bang nen
        // khong the trung giua cac loai. Thu hold truoc (duong dan pho bien hon).
        Optional<PaymentEscrowHold> maybeHold = escrowHoldRepository.findByPayosOrderCode(orderCode);
        if (maybeHold.isPresent()) {
            handleHoldPayment(maybeHold.get(), data, webhookAmount);
            return;
        }
        Optional<PaymentEscrowTopup> maybeTopup = escrowTopupRepository.findByPayosOrderCode(orderCode);
        if (maybeTopup.isPresent()) {
            handleTopupPayment(maybeTopup.get(), webhookAmount);
            return;
        }
        Optional<PlatformFeeObligation> maybeObligation = feeObligationRepository.findByPayosOrderCode(orderCode);
        if (maybeObligation.isPresent()) {
            handleFeeObligationPayment(maybeObligation.get(), webhookAmount);
            return;
        }
        Optional<RefundObligationSummary> maybeRefundObligation = complaintFacade
                .findRefundObligationByPayosOrderCode(orderCode);
        if (maybeRefundObligation.isPresent()) {
            handleRefundObligationPayment(maybeRefundObligation.get(), webhookAmount);
        }
        // Khong khop ban ghi nao (vd webhook test luc PayOS xac nhan URL dang ky) - bo qua im lang.
    }

    /**
     * Webhook khop 1 escrow hold (giu tien lan dau) - PENDING -> HELD, xem Javadoc class.
     *
     * <p>Addendum 2026-11-14 (bao cao nguoi dung - duong MAT TIEN): nhanh "hold khong con PENDING"
     * truoc day chi {@code return} im lang. Voi hold da FAILED (Poster chuyen khoan MUON, sau khi
     * PaymentEscrowExpiryJob da huy) do la mat tien that: tien da ra khoi tai khoan Poster, nam
     * trong tai khoan thu ho cua TaskConnect, khong ban ghi nao noi no ton tai. Nay tach rieng
     * {@link #handleLatePayment} de ghi nhan va hoan 100% ve tai khoan nguon. Thong tin tai khoan
     * nguon doc len TRUOC ca nhanh re - ca 2 nhanh deu can.
     */
    private void handleHoldPayment(PaymentEscrowHold hold, Map<String, Object> data, long webhookAmount) {
        String payerBankBin = stringOrNull(data.get("counterAccountBankId"));
        String payerAccountNumber = stringOrNull(data.get("counterAccountNumber"));
        String payerAccountName = stringOrNull(data.get("counterAccountName"));
        if (hold.getStatus() != EscrowHoldStatus.PENDING) {
            handleLatePayment(hold, webhookAmount, payerBankBin, payerAccountNumber, payerAccountName);
            return;
        }
        if (webhookAmount != hold.getHeldAmount()) {
            // Chu ky dung (du lieu THAT tu PayOS) nhung so tien lech voi hold dang cho - khong
            // bao gio duoc tu suy doan/lam tron, day la dau hieu loi nghiem trong (vd va orderCode,
            // sai cau hinh amount luc tao link). Nem loi de co log/alert, KHONG duoc am tham
            // markHeld voi so tien sai - webhook da duoc dedupe o tren nen PayOS retry sau se lai
            // roi vao day, khong gay xu ly lap nghiep vu.
            throw new BusinessException(ErrorCode.WEBHOOK_AMOUNT_MISMATCH);
        }

        byte[] payerAccountNumberEnc = payerAccountNumber != null ? encryptionService.encrypt(payerAccountNumber)
                : null;

        Instant now = clock.instant();
        hold.markHeld(payerBankBin, payerAccountNumberEnc, payerAccountName, now);
        try {
            escrowHoldRepository.saveAndFlush(hold);
        } catch (OptimisticLockingFailureException e) {
            // PaymentEscrowExpiryJob vua xu ly xong hang nay (FAILED) truoc khi webhook nay kip
            // commit - cuc hiem (webhook den dung luc het han) nhung VAN co the xay ra. Khong the
            // "cuu" duoc o day - tien da ve that (hold se bi FAILED oan trong tinh huong nay),
            // can job doi soat rieng (ngoai pham vi dot nay) phat hien va xu ly thu cong. Ghi ro
            // trong docs/PROGRESS-PAYMENT-MODULE.md, KHONG nuot loi im lang hoan toan - nem lai
            // de co log/alert, PayOS se retry webhook nhung lan sau cung se gap lai tinh huong
            // nay (hold da FAILED, khong con PENDING) va tu return o nhanh tren.
            throw e;
        }
        outboxPublisher.publish("ESCROW_HOLD", hold.getId(), "PaymentHeld",
                new PaymentHeldEventPayload(hold.getBookingId(), now));
    }

    /**
     * Tien ve cho 1 escrow hold KHONG con PENDING - xem Javadoc {@link #handleHoldPayment}.
     *
     * <p>Chi FAILED moi la tien MOI thuc su: hold da bi huy vi het han, link PayOS da dong ve mat
     * nghiep vu, nhung Poster van chuyen khoan (vd quet QR o tab cu, hoac ngan hang xu ly cham).
     * Ghi 1 dong payment_late_payment_refunds de hoan 100% (khong tru phi nen tang - Poster khong
     * nhan duoc dich vu gi). CHI GHI DB o day, KHONG goi PayOS: method cha dang trong
     * {@code @Transactional} (.claude/rules/14-payment-escrow.md cam goi API ben ngoai trong
     * transaction dang mo) - LatePaymentRefundJob chi ho that ngay sau, ngoai transaction.
     *
     * <p>CO Y khong kiem tra {@code webhookAmount != hold.getHeldAmount()} nhu nhanh PENDING: o day
     * khong co gi phai "khop" nua, nem WEBHOOK_AMOUNT_MISMATCH chi lam PayOS retry mai ma van khong
     * ai hoan tien. Hoan dung so tien THAT da nhan.
     *
     * <p>HELD/RELEASED/REFUNDED: khong co tien moi (webhook duoc PayOS gui lai cho 1 giao dich da
     * xu ly xong, payload khac di chut nen vuot qua dedupe payloadHash) - khong ghi gi, nhung
     * log.warn de con dau vet neu sau nay phat sinh that.
     */
    private void handleLatePayment(PaymentEscrowHold hold, long webhookAmount, String payerBankBin,
            String payerAccountNumber, String payerAccountName) {
        if (hold.getStatus() != EscrowHoldStatus.FAILED) {
            log.warn("Webhook PayOS ve cho escrow hold da o trang thai {} - khong ghi gi: holdId={}, "
                    + "bookingId={}, orderCode={}, amount={}", hold.getStatus(), hold.getId(), hold.getBookingId(),
                    hold.getPayosOrderCode(), webhookAmount);
            return;
        }
        // Lop idempotency thu 2 (sau UNIQUE(payos_order_code) cua chinh bang do): PayOS co the gui
        // lai webhook voi payload khac di chut (vuot qua dedupe payloadHash) - khong duoc tao 2
        // dong hoan tien cho cung 1 khoan.
        if (latePaymentRefundRepository.findByPayosOrderCode(hold.getPayosOrderCode()).isPresent()) {
            return;
        }
        if (payerBankBin == null || payerAccountNumber == null) {
            // Khong co tai khoan nguon thi khong the hoan tu dong. Day la tien THAT dang nam o tai
            // khoan thu ho - PHAI log muc ERROR de Admin doi soat tay voi PayOS, tuyet doi khong
            // return im lang.
            log.error("TIEN VE MUON khong hoan duoc tu dong (PayOS khong gui thong tin tai khoan nguon) - "
                    + "CAN DOI SOAT TAY: holdId={}, bookingId={}, posterId={}, orderCode={}, amount={}",
                    hold.getId(), hold.getBookingId(), hold.getPosterId(), hold.getPayosOrderCode(), webhookAmount);
            return;
        }
        latePaymentRefundRepository.save(LatePaymentRefund.record(UUID.randomUUID(), hold.getId(),
                hold.getBookingId(), hold.getPosterId(), hold.getPayosOrderCode(), webhookAmount, payerBankBin,
                encryptionService.encrypt(payerAccountNumber), payerAccountName, UUID.randomUUID().toString(),
                clock.instant()));
        log.warn("Tien ve MUON sau khi escrow hold da FAILED - da ghi nhan de hoan 100% ve tai khoan nguon: "
                + "holdId={}, bookingId={}, orderCode={}, amount={}", hold.getId(), hold.getBookingId(),
                hold.getPayosOrderCode(), webhookAmount);
    }

    /**
     * Webhook khop 1 phien topup chi phi phat sinh - PENDING -> PAID, cong deltaAmount vao
     * held_amount cua escrow hold tuong ung. KHONG publish outbox - khong co module khac can
     * bao bat dong bo (FE doc lai qua GET summary, khong co state machine nao khac phai doi).
     *
     * <p>Addendum (bao cao nguoi dung - fix "duyet nhieu lan chi tinh lan dau", xem Javadoc
     * PaymentFacadeImpl.topUpToTarget()) - topup nay co the da bi SIEU (FAILED) boi 1 lan "Nap"
     * sau do (Poster duyet them batch moi trong luc link PayOS cu van con PENDING chua tra), NHUNG
     * Poster van tra tien dung link CU that su (vd tab cu con mo, khong biet da co link moi). Webhook
     * cho link cu nay VAN la tien that da ve - KHONG duoc coi "topup da chet thi webhook la rac"
     * roi return im lang (se mat tien that cua Poster). Nhanh FAILED rieng: cong thang
     * webhookAmount vao held_amount, GIU NGUYEN status FAILED cua ban ghi nay (no da "chet" ve mat
     * nghiep vu tu lau, phien PENDING moi hon moi la nguon su that FE dang doc) - chi can dam bao
     * tien khong bien mat. PAID that su (dung luc) van la nhanh binh thuong ben duoi.
     */
    private void handleTopupPayment(PaymentEscrowTopup topup, long webhookAmount) {
        if (topup.getStatus() == EscrowTopupStatus.PAID) {
            return;
        }
        if (webhookAmount != topup.getDeltaAmount()) {
            throw new BusinessException(ErrorCode.WEBHOOK_AMOUNT_MISMATCH);
        }
        PaymentEscrowHold hold = escrowHoldRepository.findById(topup.getEscrowHoldId())
                .orElseThrow(() -> new IllegalStateException(
                        "Escrow topup " + topup.getId() + " tro toi escrow hold khong ton tai."));
        Instant now = clock.instant();
        if (topup.getStatus() == EscrowTopupStatus.FAILED) {
            hold.increaseHeldAmount(webhookAmount, now);
            try {
                escrowHoldRepository.saveAndFlush(hold);
            } catch (OptimisticLockingFailureException e) {
                throw e;
            }
            return;
        }
        topup.markPaid(now);
        hold.increaseHeldAmount(topup.getDeltaAmount(), now);
        try {
            escrowTopupRepository.saveAndFlush(topup);
            escrowHoldRepository.saveAndFlush(hold);
        } catch (OptimisticLockingFailureException e) {
            // hold.version xung dot voi 1 ghi dong thoi khac (vd job doi soat lan dau - cuc hiem vi
            // hold o day da PHAI dang HELD de co topup, khong con PENDING de job dong vao). Nem lai
            // de co log/alert - tien da ve that, khong duoc mat am tham.
            throw e;
        }
    }

    /**
     * Webhook khop 1 nghia vu nop phi nen tang (luong tien mat) - PENDING/OVERDUE -> PAID. KHONG
     * publish outbox - khong co module khac can bao bat dong bo (TaskApplicationService.apply()
     * doc truc tiep qua PaymentFacade.hasOverdueFeeObligation() moi lan Tasker ung tuyen, khong co
     * state machine nao khac phai doi).
     */
    private void handleFeeObligationPayment(PlatformFeeObligation obligation, long webhookAmount) {
        if (obligation.getStatus() == PlatformFeeObligationStatus.PAID) {
            return;
        }
        if (webhookAmount != obligation.getAmount()) {
            throw new BusinessException(ErrorCode.WEBHOOK_AMOUNT_MISMATCH);
        }
        Instant now = clock.instant();
        obligation.markPaid(now);
        try {
            feeObligationRepository.saveAndFlush(obligation);
        } catch (OptimisticLockingFailureException e) {
            throw e;
        }
    }

    /**
     * Webhook khop 1 nghia vu hoan tien khieu nai (module Complaint) - PENDING_PAYMENT/OVERDUE ->
     * PAID. Goi qua ComplaintFacade (khong duoc truy van/doi entity cua module Complaint truc
     * tiep, xem Javadoc ComplaintFacade.markRefundObligationPaid()). KHONG publish outbox -
     * RefundPayoutJob tu quet status=PAID dinh ky, khong co module khac can bao bat dong bo.
     */
    private void handleRefundObligationPayment(RefundObligationSummary obligation, long webhookAmount) {
        if (obligation.status() == RefundObligationStatus.PAID
                || obligation.status() == RefundObligationStatus.REFUNDED_TO_POSTER) {
            return;
        }
        if (webhookAmount != obligation.taskerPaymentAmount()) {
            throw new BusinessException(ErrorCode.WEBHOOK_AMOUNT_MISMATCH);
        }
        complaintFacade.markRefundObligationPaid(obligation.id(), webhookAmount);
    }

    private String stringOrNull(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    /** Serialize object "data" cua webhook ve JSON canonical (Jackson giu thu tu key nhu luc parse) - dung lam noi dung hash dedupe. */
    private String canonicalJson(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            return data.toString();
        }
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 luon san co tren JVM chuan, khong bao gio xay ra.", e);
        }
    }
}
