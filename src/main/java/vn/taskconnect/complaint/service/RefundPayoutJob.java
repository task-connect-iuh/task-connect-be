package vn.taskconnect.complaint.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.complaint.api.RefundObligationStatus;
import vn.taskconnect.complaint.entity.RefundObligation;
import vn.taskconnect.complaint.repository.RefundObligationRepository;
import vn.taskconnect.payment.api.PaymentFacade;

/**
 * Quet dinh ky cac nghia vu hoan tien da PAID (Tasker da tra 92% qua PayOS) nhung chua co
 * payosPayoutId - chi ho TOAN BO totalRefundAmount (= taskerPaymentAmount + platformContributionAmount,
 * KHONG phai chi taskerPaymentAmount, xem Javadoc RefundObligation) ve posterBankAccountId qua
 * PaymentFacade.payoutToBankAccount() (giai ma so tai khoan BAT BUOC nam trong module Payment).
 * payosOrderCode cua obligation la cua link Tasker tra, idempotencyKey chi ho dung id cua chinh
 * obligation (khac namespace, khong trung voi payosOrderCode). Loi PayOS tam thoi (PAYOS_UNAVAILABLE)
 * thi bo qua, thu lai o lan quet sau - mirror PaymentPayoutRetryJob.
 */
@Component
class RefundPayoutJob {

    private final RefundObligationRepository obligationRepository;
    private final PaymentFacade paymentFacade;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    RefundPayoutJob(RefundObligationRepository obligationRepository, PaymentFacade paymentFacade,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.obligationRepository = obligationRepository;
        this.paymentFacade = paymentFacade;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach id doc o truy van rieng, moi nghia vu xu ly doc lap. */
    @Scheduled(fixedDelay = 60_000)
    public void payoutDueRefunds() {
        List<RefundObligation> due = obligationRepository
                .findByStatusAndPayosPayoutIdIsNull(RefundObligationStatus.PAID);
        for (RefundObligation obligation : due) {
            payoutOne(obligation.getId(), obligation.getPosterBankAccountId(), obligation.getPosterId(),
                    obligation.getTotalRefundAmount());
        }
    }

    private void payoutOne(UUID obligationId, UUID posterBankAccountId, UUID posterId, long totalRefundAmount) {
        String payosPayoutId;
        try {
            payosPayoutId = paymentFacade.payoutToBankAccount(posterBankAccountId, posterId, totalRefundAmount,
                    "TaskConnect chi ho hoan tien", obligationId.toString());
        } catch (BusinessException e) {
            return; // PayOS loi/tai khoan khong hop le - giu nguyen, thu lai lan quet sau.
        }
        Instant now = clock.instant();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            RefundObligation obligation = obligationRepository.findById(obligationId).orElse(null);
            if (obligation == null || obligation.getStatus() != RefundObligationStatus.PAID
                    || obligation.getPayosPayoutId() != null) {
                return;
            }
            obligation.attachPayoutId(payosPayoutId);
            obligation.markRefunded(now);
            obligationRepository.save(obligation);
        });
    }
}
