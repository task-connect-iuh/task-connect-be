package vn.taskconnect.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;
import vn.taskconnect.payment.repository.PaymentEscrowTopupRepository;

/**
 * Quet dinh ky cac phien "Nap" chi phi phat sinh con PENDING da qua expiresAt (quyet dinh nguoi
 * dung 2026-10-14, dong OPEN-QUESTIONS.md "Het han thanh toan chi phi phat sinh" - cung nguong
 * escrow_payment_timeout_minutes voi lan giu tien dau tien) - chuyen FAILED. CUNG nguyen tac doi
 * soat voi PaymentEscrowExpiryJob (holdd lan dau): hoi lai PayOS TRUOC khi ket luan that bai,
 * tranh huy oan 1 phien Poster THAT SU da tra tien nhung webhook den tre; neu PayOS xac nhan PAID
 * ma webhook chua toi, tu "cuu" bang cach cong delta_amount vao held_amount (giong webhook that).
 *
 * <p>KHONG tu doi gi ben Task module (batch chi phi phat sinh) o day - Payment khong duoc goi
 * nguoc len Task. Viec chuyen batch APPROVED -> EXPIRED la "lazy", xay ra lan tiep theo Task doc
 * tong hop tien qua BookingFacade.getEscrowBreakdown() (xem TaskExtraCostService.buildSummary()),
 * dua vao PaymentEscrowTopup moi nhat cua hold da FAILED ma job nay vua ghi.
 */
@Component
class PaymentEscrowTopupExpiryJob {

    private final PaymentEscrowTopupRepository escrowTopupRepository;
    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PayOsClient payOsClient;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PaymentEscrowTopupExpiryJob(PaymentEscrowTopupRepository escrowTopupRepository,
            PaymentEscrowHoldRepository escrowHoldRepository, PayOsClient payOsClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.escrowTopupRepository = escrowTopupRepository;
        this.escrowHoldRepository = escrowHoldRepository;
        this.payOsClient = payOsClient;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach id doc o truy van rieng, moi id xu ly doc lap qua processOne(). */
    @Scheduled(fixedDelay = 60_000)
    public void sweepExpiredTopups() {
        Instant now = clock.instant();
        List<PaymentEscrowTopup> expired = escrowTopupRepository
                .findByStatusAndExpiresAtBefore(EscrowTopupStatus.PENDING, now);
        for (PaymentEscrowTopup topup : expired) {
            processOne(topup.getId(), topup.getPayosOrderCode(), now);
        }
    }

    private void processOne(UUID topupId, String payosOrderCode, Instant now) {
        if (payosOrderCode == null) {
            markFailedSafely(topupId, now);
            return;
        }
        ReconcileResult reconciled = reconcileWithPayOs(payosOrderCode);
        if (reconciled == ReconcileResult.UNKNOWN) {
            return; // PayOS khong phan hoi duoc - giu nguyen PENDING, thu lai lan quet sau.
        }
        if (reconciled == ReconcileResult.PAID) {
            markPaidSafely(topupId, now);
            return;
        }
        markFailedSafely(topupId, now);
    }

    private ReconcileResult reconcileWithPayOs(String payosOrderCode) {
        try {
            long orderCode = Long.parseLong(payosOrderCode);
            PayOsClient.PaymentLink link = payOsClient.getPaymentLinkByOrderCode(orderCode);
            return "PAID".equalsIgnoreCase(link.status()) ? ReconcileResult.PAID : ReconcileResult.NOT_PAID;
        } catch (PayOsApiException | NumberFormatException e) {
            return ReconcileResult.UNKNOWN;
        }
    }

    private enum ReconcileResult {
        PAID, NOT_PAID, UNKNOWN
    }

    private void markFailedSafely(UUID topupId, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentEscrowTopup topup = escrowTopupRepository.findById(topupId).orElse(null);
            if (topup == null || topup.getStatus() != EscrowTopupStatus.PENDING) {
                return;
            }
            topup.markFailed(now);
            try {
                escrowTopupRepository.saveAndFlush(topup);
            } catch (OptimisticLockingFailureException e) {
                // Webhook vua xu ly xong truoc - coi nhu dung, bo qua.
            }
        });
    }

    /** Doi soat phat hien PayOS THAT SU da PAID nhung webhook chua toi/bi mat - "cuu" giong webhook that. */
    private void markPaidSafely(UUID topupId, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentEscrowTopup topup = escrowTopupRepository.findById(topupId).orElse(null);
            if (topup == null || topup.getStatus() != EscrowTopupStatus.PENDING) {
                return;
            }
            PaymentEscrowHold hold = escrowHoldRepository.findById(topup.getEscrowHoldId()).orElse(null);
            if (hold == null) {
                return;
            }
            topup.markPaid(now);
            hold.increaseHeldAmount(topup.getDeltaAmount(), now);
            try {
                escrowTopupRepository.saveAndFlush(topup);
                escrowHoldRepository.saveAndFlush(hold);
            } catch (OptimisticLockingFailureException e) {
                // Webhook vua xu ly xong truoc - coi nhu dung, bo qua.
            }
        });
    }
}
