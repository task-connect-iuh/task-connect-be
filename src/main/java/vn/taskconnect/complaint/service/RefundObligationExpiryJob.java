package vn.taskconnect.complaint.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.complaint.api.RefundObligationStatus;
import vn.taskconnect.complaint.entity.RefundObligation;
import vn.taskconnect.complaint.repository.RefundObligationRepository;
import vn.taskconnect.payment.api.PaymentFacade;

/**
 * Quet dinh ky cac nghia vu hoan tien con PENDING_PAYMENT da qua dueAt (3 ngay, AdminFacade.
 * getRefundObligationPaymentDeadlineDays()) - chuyen OVERDUE de chan Tasker nhan viec moi
 * (PaymentFacade.hasOverdueRefundObligation()) cho den khi tra xong/bi tru vao payout ke tiep.
 * Cung nguyen tac doi soat voi PlatformFeeObligationExpiryJob (module Payment): hoi lai PayOS
 * TRUOC khi ket luan qua han qua PaymentFacade.isGenericCheckoutLinkPaid() (PayOsClient la ha
 * tang rieng cua module Payment, khong duoc goi truc tiep tu day) - tranh danh OVERDUE oan 1
 * nghia vu THAT SU da tra nhung webhook den tre/bi mat.
 */
@Component
class RefundObligationExpiryJob {

    private final RefundObligationRepository obligationRepository;
    private final PaymentFacade paymentFacade;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    RefundObligationExpiryJob(RefundObligationRepository obligationRepository, PaymentFacade paymentFacade,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.obligationRepository = obligationRepository;
        this.paymentFacade = paymentFacade;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach id doc o truy van rieng, moi nghia vu xu ly doc lap. */
    @Scheduled(fixedDelay = 60_000)
    public void sweepOverdueObligations() {
        Instant now = clock.instant();
        List<RefundObligation> expired = obligationRepository
                .findByStatusAndDueAtBefore(RefundObligationStatus.PENDING_PAYMENT, now);
        for (RefundObligation obligation : expired) {
            processOne(obligation.getId(), obligation.getPayosOrderCode(), now);
        }
    }

    private void processOne(UUID obligationId, String payosOrderCode, Instant now) {
        if (payosOrderCode == null) {
            markOverdueSafely(obligationId);
            return;
        }
        Optional<Boolean> reconciled = paymentFacade.isGenericCheckoutLinkPaid(payosOrderCode);
        if (reconciled.isEmpty()) {
            return; // PayOS khong phan hoi duoc - giu nguyen PENDING_PAYMENT, thu lai lan quet sau.
        }
        if (reconciled.get()) {
            markPaidSafely(obligationId, now);
            return;
        }
        markOverdueSafely(obligationId);
    }

    private void markOverdueSafely(UUID obligationId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            RefundObligation obligation = obligationRepository.findById(obligationId).orElse(null);
            if (obligation == null || obligation.getStatus() != RefundObligationStatus.PENDING_PAYMENT) {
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
            RefundObligation obligation = obligationRepository.findById(obligationId).orElse(null);
            if (obligation == null || obligation.getStatus() != RefundObligationStatus.PENDING_PAYMENT) {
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
