package vn.taskconnect.payment.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.api.PaymentFacade;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;

/**
 * Quet dinh ky cac ban ghi tam giu da REFUNDED (Booking.cancelByPoster() huy 1 booking CONFIRMED)
 * nhung chua chi ho PayOS xong ve tai khoan nguon cua Poster - mirror RefundPayoutJob. Moi lan quet
 * goi lai PaymentFacadeImpl.payoutEscrowRefund() cho tung hold, method do tu idempotent (kiem tra
 * refundPayosPayoutId == null truoc khi payout) nen goi lai nhieu lan an toan. Loi PayOS tam thoi
 * (PAYOS_UNAVAILABLE) thi bo qua, thu lai o lan quet sau.
 */
@Component
class EscrowRefundPayoutJob {

    private static final Logger log = LoggerFactory.getLogger(EscrowRefundPayoutJob.class);

    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PaymentFacade paymentFacade;

    EscrowRefundPayoutJob(PaymentEscrowHoldRepository escrowHoldRepository, PaymentFacade paymentFacade) {
        this.escrowHoldRepository = escrowHoldRepository;
        this.paymentFacade = paymentFacade;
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
}
