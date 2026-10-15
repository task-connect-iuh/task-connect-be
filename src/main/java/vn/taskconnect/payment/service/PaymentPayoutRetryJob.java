package vn.taskconnect.payment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.taskconnect.payment.api.WithdrawRequestStatus;
import vn.taskconnect.payment.entity.PaymentWithdrawRequest;
import vn.taskconnect.payment.repository.PaymentWithdrawRequestRepository;

/**
 * Quet dinh ky cac yeu cau chi tra PENDING da qua lan dau that bai va dang cho den luot thu lai
 * (nextRetryAt <= now) - Checkpoint 9, quyet dinh nguoi dung ve lich retry cu the (xem
 * PayoutRetryPolicy: 1/5/15/30/60 phut, toi da 6 lan ke ca lan dau). Goi THANG
 * PaymentFacadeImpl.attemptPayout() (cung package payment.service, package-private nen inject
 * duoc truc tiep kieu concrete) de tai su dung Y NGUYEN logic goi PayOS/xu ly ket qua voi lan dau
 * tien trong payoutReleasedEarnings() - tranh lap lai 2 noi, chi khac attemptsSoFar lay tu
 * request.getRetryCount() thay vi 0.
 */
@Component
class PaymentPayoutRetryJob {

    private final PaymentWithdrawRequestRepository withdrawRequestRepository;
    private final PaymentFacadeImpl paymentFacadeImpl;
    private final Clock clock;

    PaymentPayoutRetryJob(PaymentWithdrawRequestRepository withdrawRequestRepository,
            PaymentFacadeImpl paymentFacadeImpl, Clock clock) {
        this.withdrawRequestRepository = withdrawRequestRepository;
        this.paymentFacadeImpl = paymentFacadeImpl;
        this.clock = clock;
    }

    /**
     * Chay moi 30 giay (can do min hon cac job khac trong module vi lan thu lai dau tien chi
     * cach 1 phut) - danh sach doc o 1 truy van rieng, moi yeu cau xu ly doc lap qua
     * attemptPayout() (tu mo transaction rieng cho ban than lan goi PayOS do, mot yeu cau
     * loi/cham khong lam hong ca vong quet).
     */
    @Scheduled(fixedDelay = 30_000)
    public void retryDuePayouts() {
        Instant now = clock.instant();
        List<PaymentWithdrawRequest> due = withdrawRequestRepository
                .findByStatusAndNextRetryAtLessThanEqual(WithdrawRequestStatus.PENDING, now);
        for (PaymentWithdrawRequest request : due) {
            paymentFacadeImpl.attemptPayout(request, request.getAccountId(), request.getRetryCount());
        }
    }
}
