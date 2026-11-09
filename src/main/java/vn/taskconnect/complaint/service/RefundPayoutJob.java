package vn.taskconnect.complaint.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(RefundPayoutJob.class);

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
            // BUG DA SUA (2026-11-09, nguoi dung bao cao khong bao gio chi ho duoc) - 2 loi giong
            // het bug da tung gap/sua o attemptPayout() (xem Javadoc truong do):
            // (1) description cu "TaskConnect chi ho hoan tien" dai 28 ky tu, vuot gioi han 25 ky
            // tu cua PayOS (code=20) -> rut gon con "TaskConnect hoan tien" (21 ky tu);
            // (2) idempotencyKey cu dung thang obligationId.toString() - CO DINH qua moi lan quet
            // (job nay chay lai moi 60s cho toi khi thanh cong) nen lan goi dau loi (vd do loi (1))
            // se khoa vinh vien khoa do, moi lan thu lai sau deu bi PayOS tra code=606 "idempotency
            // key da ton tai" - dung UUID ngau nhien MOI lan goi thay vi khoa co dinh theo obligation.
            payosPayoutId = paymentFacade.payoutToBankAccount(posterBankAccountId, posterId, totalRefundAmount,
                    "TaskConnect hoan tien", UUID.randomUUID().toString());
        } catch (BusinessException e) {
            log.warn("PayOS chi ho hoan tien that bai cho refundObligationId={}, posterId={}, amount={}: {}",
                    obligationId, posterId, totalRefundAmount, e.getMessage());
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
