package vn.taskconnect.payment.service;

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
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;

/**
 * Quet dinh ky cac ban ghi tam giu da REFUNDED (Booking.cancelByPoster() huy 1 booking CONFIRMED)
 * nhung chua chi ho PayOS xong ve tai khoan nguon cua Poster - mirror RefundPayoutJob. Moi lan quet
 * goi lai PaymentFacadeImpl.payoutEscrowRefund() cho tung hold, method do tu idempotent (kiem tra
 * refundPayosPayoutId == null truoc khi payout) nen goi lai nhieu lan an toan. Loi PayOS tam thoi
 * (PAYOS_UNAVAILABLE) thi bo qua, thu lai o lan quet sau.
 *
 * <p>reconcile() them (vang loi phat hien 2026-11-26) - truoc day job nay CHI goi PayOS 1 lan roi
 * vinh vien bo qua hold ngay sau khi refundPayosPayoutId duoc gan (dieu kien
 * findByStatusAndRefundPayosPayoutIdIsNull khong con dung), bat chap PayOS co thuc su chi tien
 * thanh cong hay khong - khong co webhook nao bao ket qua payout ve. Them method nay, mirror
 * PaymentWithdrawReconciliationJob: hoi lai PayOS qua getPayout() cho toi khi approvalState ve
 * trang thai cuoi. KHAC voi nhanh rut tien Tasker: khong co wallet balance de dao nguoc khi that
 * bai (tien la cua Poster, khong qua vi noi bo), nen chi ghi nhan refundFailureReason de ops/admin
 * biet ma can tay - chua co man quan tri cho truong hop nay (xem Javadoc markRefundFailed()).
 */
@Component
class EscrowRefundPayoutJob {

    private static final Logger log = LoggerFactory.getLogger(EscrowRefundPayoutJob.class);

    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PaymentFacade paymentFacade;
    private final PayOsClient payOsClient;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    EscrowRefundPayoutJob(PaymentEscrowHoldRepository escrowHoldRepository, PaymentFacade paymentFacade,
            PayOsClient payOsClient, PlatformTransactionManager transactionManager, Clock clock) {
        this.escrowHoldRepository = escrowHoldRepository;
        this.paymentFacade = paymentFacade;
        this.payOsClient = payOsClient;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /** Chay moi phut - danh sach hold doc o truy van rieng, moi hold xu ly doc lap. */
    @Scheduled(fixedDelay = 60_000)
    public void payoutDueRefunds() {
        List<PaymentEscrowHold> due = escrowHoldRepository
                .findByStatusAndRefundPayosPayoutIdIsNull(EscrowHoldStatus.REFUNDED);
        for (PaymentEscrowHold hold : due) {
            try {
                paymentFacade.payoutEscrowRefund(hold.getBookingId());
            } catch (BusinessException e) {
                log.warn("PayOS chi ho hoan tien that bai cho bookingId={}: {}", hold.getBookingId(),
                        e.getMessage());
                // PayOS loi/tai khoan khong hop le - giu nguyen, thu lai lan quet sau.
            }
        }
    }

    /** Chay moi phut (lech pha voi payoutDueRefunds vi doc truy van khac) - doi chieu ket qua that cua payout da goi. */
    @Scheduled(fixedDelay = 60_000)
    public void reconcilePendingPayouts() {
        List<PaymentEscrowHold> pending = escrowHoldRepository
                .findByRefundPayosPayoutIdIsNotNullAndRefundCompletedAtIsNullAndRefundFailureReasonIsNull();
        for (PaymentEscrowHold hold : pending) {
            reconcileOne(hold.getId(), hold.getRefundPayosPayoutId(), hold.getBookingId());
        }
    }

    /** Hoi lai PayOS (NGOAI transaction DB) roi ghi ket qua trong 1 transaction NGAN RIENG cho dung hold nay. */
    private void reconcileOne(UUID holdId, String payosPayoutId, UUID bookingId) {
        PayOsClient.Payout payout;
        try {
            payout = payOsClient.getPayout(payosPayoutId);
        } catch (PayOsApiException e) {
            return; // PayOS khong phan hoi duoc/loi tam thoi - giu nguyen, thu lai lan quet sau.
        }
        String state = payout.approvalState();
        if ("COMPLETED".equalsIgnoreCase(state)) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                PaymentEscrowHold reloaded = escrowHoldRepository.findById(holdId).orElse(null);
                if (reloaded != null && reloaded.getRefundCompletedAt() == null) {
                    reloaded.markRefundCompleted(clock.instant());
                }
            });
        } else if (isTerminalFailure(state)) {
            log.warn("PayOS tu choi/huy payout hoan tien cho bookingId={}, trang thai={}", bookingId, state);
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                PaymentEscrowHold reloaded = escrowHoldRepository.findById(holdId).orElse(null);
                if (reloaded != null && reloaded.getRefundFailureReason() == null) {
                    reloaded.markRefundFailed("PayOS tu choi/huy payout: " + state, clock.instant());
                }
            });
        }
        // Cac trang thai trung gian khac (DRAFTING/SUBMITTED/SCHEDULED) - giu nguyen, cho lan quet sau.
    }

    /** PayOS tu choi/huy payout - mot trong cac trang thai cuoi KHONG thanh cong, xem PayoutApprovalState cua SDK chinh thuc. */
    private boolean isTerminalFailure(String state) {
        return "REJECTED".equalsIgnoreCase(state) || "CANCELLED".equalsIgnoreCase(state)
                || "FAILED".equalsIgnoreCase(state) || "PARTIAL_COMPLETED".equalsIgnoreCase(state);
    }
}
