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
import vn.taskconnect.payment.api.PlatformFeeObligationStatus;
import vn.taskconnect.payment.entity.PlatformFeeObligation;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PlatformFeeObligationRepository;

/**
 * Quet dinh ky cac nghia vu nop phi nen tang (luong tien mat, quyet dinh nguoi dung 2026-10-15)
 * con PENDING da qua dueAt - chuyen OVERDUE de TaskApplicationService.apply() chan Tasker ung
 * tuyen viec moi cho den khi tra xong. Cung nguyen tac doi soat voi PaymentEscrowTopupExpiryJob:
 * hoi lai PayOS TRUOC khi ket luan qua han, tranh danh dau OVERDUE oan 1 nghia vu Tasker THAT SU
 * da tra nhung webhook den tre; neu PayOS xac nhan PAID ma webhook chua toi, tu "cuu" bang cach
 * markPaid() luon (giong webhook that).
 */
@Component
class PlatformFeeObligationExpiryJob {

    private final PlatformFeeObligationRepository obligationRepository;
    private final PayOsClient payOsClient;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PlatformFeeObligationExpiryJob(PlatformFeeObligationRepository obligationRepository, PayOsClient payOsClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.obligationRepository = obligationRepository;
        this.payOsClient = payOsClient;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach id doc o truy van rieng, moi id xu ly doc lap qua processOne(). */
    @Scheduled(fixedDelay = 60_000)
    public void sweepOverdueObligations() {
        Instant now = clock.instant();
        List<PlatformFeeObligation> expired = obligationRepository
                .findByStatusAndDueAtBefore(PlatformFeeObligationStatus.PENDING, now);
        for (PlatformFeeObligation obligation : expired) {
            processOne(obligation.getId(), obligation.getPayosOrderCode(), now);
        }
    }

    private void processOne(UUID obligationId, String payosOrderCode, Instant now) {
        if (payosOrderCode == null) {
            markOverdueSafely(obligationId);
            return;
        }
        ReconcileResult reconciled = reconcileWithPayOs(payosOrderCode);
        if (reconciled == ReconcileResult.UNKNOWN) {
            return; // PayOS khong phan hoi duoc - giu nguyen PENDING, thu lai lan quet sau.
        }
        if (reconciled == ReconcileResult.PAID) {
            markPaidSafely(obligationId, now);
            return;
        }
        markOverdueSafely(obligationId);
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

    private void markOverdueSafely(UUID obligationId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PlatformFeeObligation obligation = obligationRepository.findById(obligationId).orElse(null);
            if (obligation == null || obligation.getStatus() != PlatformFeeObligationStatus.PENDING) {
                return;
            }
            obligation.markOverdue();
            try {
                obligationRepository.saveAndFlush(obligation);
            } catch (OptimisticLockingFailureException e) {
                // Webhook vua xu ly xong truoc - coi nhu dung, bo qua.
            }
        });
    }

    /** Doi soat phat hien PayOS THAT SU da PAID nhung webhook chua toi/bi mat - "cuu" giong webhook that. */
    private void markPaidSafely(UUID obligationId, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PlatformFeeObligation obligation = obligationRepository.findById(obligationId).orElse(null);
            if (obligation == null || obligation.getStatus() != PlatformFeeObligationStatus.PENDING) {
                return;
            }
            obligation.markPaid(now);
            try {
                obligationRepository.saveAndFlush(obligation);
            } catch (OptimisticLockingFailureException e) {
                // Webhook vua xu ly xong truoc - coi nhu dung, bo qua.
            }
        });
    }
}
