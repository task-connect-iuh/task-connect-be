package vn.taskconnect.payment.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.payment.entity.LatePaymentRefund;
import vn.taskconnect.payment.repository.LatePaymentRefundRepository;

/**
 * Quet dinh ky cac khoan tien chuyen khoan VE MUON chua chi ho xong (payos_payout_id IS NULL) va
 * hoan ve tai khoan nguon - mirror EscrowRefundPayoutJob. Nguon cac dong nay la
 * PaymentWebhookService.handleLatePayment(), chay trong transaction cua webhook nen KHONG duoc goi
 * PayOS tai do (.claude/rules/14-payment-escrow.md); job nay la nua con lai cua cap "ghi truoc, chi
 * sau".
 *
 * <p>KHONG bo cuoc sau N lan nhu PayoutRetryPolicy (dung cho rut tien cua Tasker, co nut "thu lai"
 * de Tasker tu kich hoat): day la tien cua Poster ma he thong dang giu nham, khong co ai de bam nut
 * thu lai, nen cu thu moi phut cho den khi xong - mirror EscrowRefundPayoutJob. Qua nguong
 * PayoutRetryPolicy.MAX_ATTEMPTS thi nang muc log len ERROR de dong treo noi len trong monitoring
 * thay vi chim trong log.warn moi phut.
 */
@Component
class LatePaymentRefundJob {

    private static final Logger log = LoggerFactory.getLogger(LatePaymentRefundJob.class);

    private final LatePaymentRefundRepository latePaymentRefundRepository;
    private final LatePaymentRefundService latePaymentRefundService;

    LatePaymentRefundJob(LatePaymentRefundRepository latePaymentRefundRepository,
            LatePaymentRefundService latePaymentRefundService) {
        this.latePaymentRefundRepository = latePaymentRefundRepository;
        this.latePaymentRefundService = latePaymentRefundService;
    }

    /** Chay moi phut - danh sach doc o truy van rieng, moi khoan xu ly doc lap, cu nhat truoc. */
    @Scheduled(fixedDelay = 60_000)
    public void payoutDueLateRefunds() {
        List<LatePaymentRefund> due = latePaymentRefundRepository.findByPayosPayoutIdIsNullOrderByCreatedAtAsc();
        for (LatePaymentRefund refund : due) {
            try {
                latePaymentRefundService.payout(refund.getId());
            } catch (BusinessException e) {
                if (PayoutRetryPolicy.isExhausted(refund.getAttemptCount() + 1)) {
                    log.error("Hoan tien ve muon that bai qua {} lan - CAN DOI SOAT TAY: refundId={}, "
                            + "bookingId={}, amount={}, loi={}", refund.getAttemptCount() + 1, refund.getId(),
                            refund.getBookingId(), refund.getAmount(), e.getMessage());
                } else {
                    log.warn("Hoan tien ve muon that bai, se thu lai: refundId={}, bookingId={}, loi={}",
                            refund.getId(), refund.getBookingId(), e.getMessage());
                }
                // Giu nguyen dong do, thu lai lan quet sau - khong co trang thai "FAILED han".
            }
        }
    }
}
