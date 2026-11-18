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
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.entity.PaymentEscrowHold;
import vn.taskconnect.payment.infrastructure.OutboxPublisher;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.infrastructure.PaymentFailedEventPayload;
import vn.taskconnect.payment.infrastructure.PaymentHeldEventPayload;
import vn.taskconnect.payment.repository.PaymentEscrowHoldRepository;

/**
 * Quet dinh ky cac ban ghi tam giu con PENDING da qua expiresAt (Poster khong thanh toan kip
 * trong admin.system_parameters.escrow_payment_timeout_minutes) - chuyen FAILED + publish
 * PaymentFailed de Task mo lai cong viec cho Poster chon Tasker khac.
 *
 * <p>Addendum (quyet dinh nguoi dung - sau khi ra soat rui ro rang buoc): 2 van de bat buoc phai
 * xu ly, khong duoc bo qua vi day la tien that:
 * <ul>
 * <li><b>Doi soat truoc khi ket luan that bai</b> - webhook PayOS co the den TRE (mang cham, PayOS
 * qua tai...) dung luc het han. Neu cu nhay vao ket luan FAILED ma khong hoi lai PayOS, co the
 * huy oan 1 booking ma Poster THAT SU da tra tien. Goi payOsClient.getPaymentLinkByOrderCode()
 * NGOAI transaction DB TRUOC (.claude/rules/14-payment-escrow.md "cam goi API ben ngoai trong
 * transaction dang mo") - chi FAILED khi PayOS xac nhan RO RANG khong phai PAID; neu goi PayOS
 * loi (mang/PayOS tam thoi khong phan hoi), BO QUA hang do o lan quet nay (giu nguyen PENDING,
 * thu lai lan sau) - dung tinh than "Sepay khong phan hoi trong thoi gian cau hinh: giu giao dich
 * o trang thai cho" cua 14-payment-escrow.md, khong tu danh dau that bai khi khong chac chan.</li>
 * <li><b>Tranh dung do voi webhook</b> - job nay va PaymentWebhookService co the cung doc/ghi 1
 * hang payment_escrow_holds gan nhu dong thoi (webhook den dung luc job dang quet). Dung
 * saveAndFlush() + bat OptimisticLockingFailureException (cot version) CHO TUNG HANG, trong
 * TRANSACTION RIENG tung hang (TransactionTemplate, khong phai @Transactional bao ca method - 1
 * hang loi/xung dot KHONG duoc lam hong ca vong quet, ca ve mat transaction lan logic).</li>
 * </ul>
 */
@Component
class PaymentEscrowExpiryJob {

    private final PaymentEscrowHoldRepository escrowHoldRepository;
    private final PayOsClient payOsClient;
    private final OutboxPublisher outboxPublisher;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    PaymentEscrowExpiryJob(PaymentEscrowHoldRepository escrowHoldRepository, PayOsClient payOsClient,
            OutboxPublisher outboxPublisher, PlatformTransactionManager transactionManager, Clock clock) {
        this.escrowHoldRepository = escrowHoldRepository;
        this.payOsClient = payOsClient;
        this.outboxPublisher = outboxPublisher;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Chay moi 15 giay - danh sach id doc o transaction readonly ngan, moi id xu ly rieng (xem
     * processOne()). TRUOC day 60 giay: tu luc dong ho FE ve 00:00 den luc job ket luan, Poster
     * nhin thay 1 trang "da het han" ma he thong chua quyet dinh gi, keo dai toi 1 phut. 15 giay
     * la danh doi giua do tre do va so lan goi PayOS khi doi soat (chi goi cho hold DA qua han,
     * so luong rat nho). Khong lay ngan hon nua vi moi hold qua han deu keo 1 lan goi
     * getPaymentLinkByOrderCode() dong bo.
     */
    @Scheduled(fixedDelay = 15_000)
    public void sweepExpiredHolds() {
        Instant now = clock.instant();
        List<PaymentEscrowHold> expired = escrowHoldRepository.findByStatusAndExpiresAtBefore(
                EscrowHoldStatus.PENDING, now);
        for (PaymentEscrowHold hold : expired) {
            processOne(hold.getId(), hold.getPayosOrderCode(), now);
        }
    }

    /**
     * Xu ly dung 1 hold: doi soat PayOS (NGOAI transaction DB) roi ghi ket qua trong 1
     * transaction NGAN RIENG cho hang nay (TransactionTemplate) - xem Javadoc class.
     */
    private void processOne(UUID holdId, String payosOrderCode, Instant now) {
        if (payosOrderCode == null) {
            // Chua tung goi PayOS thanh cong (requestCheckoutLink loi luc dau) - khong co gi de
            // doi soat, chac chan khong co tien nao da chuyen. An toan FAILED thang.
            markFailedSafely(holdId, now);
            return;
        }
        ReconcileResult reconciled = reconcileWithPayOs(payosOrderCode);
        if (reconciled == ReconcileResult.UNKNOWN) {
            return; // PayOS khong phan hoi duoc/loi tam thoi - giu nguyen PENDING, thu lai lan sau.
        }
        if (reconciled == ReconcileResult.PAID) {
            markHeldSafely(holdId, now);
            return;
        }
        markFailedSafely(holdId, now);
    }

    /** Hoi lai PayOS xem orderCode nay thuc su da PAID chua - KHONG goi trong transaction DB nao. */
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

    private void markFailedSafely(UUID holdId, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentEscrowHold hold = escrowHoldRepository.findById(holdId).orElse(null);
            if (hold == null || hold.getStatus() != EscrowHoldStatus.PENDING) {
                return;
            }
            hold.markFailed(now);
            try {
                escrowHoldRepository.saveAndFlush(hold);
            } catch (OptimisticLockingFailureException e) {
                return; // Webhook vua xu ly xong hang nay truoc - coi nhu dung, bo qua.
            }
            outboxPublisher.publish("ESCROW_HOLD", hold.getId(), "PaymentFailed",
                    new PaymentFailedEventPayload(hold.getBookingId(), now));
        });
    }

    /**
     * Doi soat phat hien PayOS THAT SU da PAID nhung webhook chua toi/bi mat - tu "cuu" bang
     * cach chuyen HELD giong webhook, KHONG danh dau FAILED oan. Khong co du lieu payer_* that su
     * (chi webhook moi mang theo, GET payment-requests khong tra ve day du thong tin tai khoan
     * nguon) - de null, gioi han bieu da ghi trong docs/PROGRESS-PAYMENT-MODULE.md (anh huong
     * hoan tien tu dong sau nay cho dung truong hop hiem nay, chap nhan duoc).
     */
    private void markHeldSafely(UUID holdId, Instant now) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PaymentEscrowHold hold = escrowHoldRepository.findById(holdId).orElse(null);
            if (hold == null || hold.getStatus() != EscrowHoldStatus.PENDING) {
                return;
            }
            hold.markHeld(null, null, null, now);
            try {
                escrowHoldRepository.saveAndFlush(hold);
            } catch (OptimisticLockingFailureException e) {
                return; // Webhook vua xu ly xong hang nay truoc - coi nhu dung, bo qua.
            }
            outboxPublisher.publish("ESCROW_HOLD", hold.getId(), "PaymentHeld",
                    new PaymentHeldEventPayload(hold.getBookingId(), now));
        });
    }
}
