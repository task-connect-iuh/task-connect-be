package vn.taskconnect.payment.service;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.payment.entity.LatePaymentRefund;
import vn.taskconnect.payment.infrastructure.PayOsApiException;
import vn.taskconnect.payment.infrastructure.PayOsClient;
import vn.taskconnect.payment.repository.LatePaymentRefundRepository;

/**
 * Chi ho that khoan tien chuyen khoan VE MUON ve tai khoan nguon cua Poster (xem V140 va
 * PaymentWebhookService.handleLatePayment() ve ly do khoan nay ton tai). Tach khoi PaymentFacade CO
 * Y: khong module nao ngoai Payment can goi viec nay, ma Facade la bien gioi dung cho loi goi
 * LIEN module (.claude/rules/10-module-boundary.md) - mo rong API cong khai cho 1 viec noi bo chi
 * lam bien gioi do kem ro rang. Chi LatePaymentRefundJob goi vao day.
 *
 * <p>KHONG {@code @Transactional} tren method payout (goi PayOsClient ben trong) - mirror cau truc
 * PaymentFacadeImpl.payoutEscrowRefund()/attemptPayout(): goi PayOS ngoai transaction, roi mo 1
 * TransactionTemplate RAT NGAN chi de gan ket qua.
 */
@Service
public class LatePaymentRefundService {

    private static final Logger log = LoggerFactory.getLogger(LatePaymentRefundService.class);

    private final LatePaymentRefundRepository latePaymentRefundRepository;
    private final PayOsClient payOsClient;
    private final AesEncryptionService encryptionService;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    public LatePaymentRefundService(LatePaymentRefundRepository latePaymentRefundRepository, PayOsClient payOsClient,
            AesEncryptionService encryptionService, PlatformTransactionManager transactionManager, Clock clock) {
        this.latePaymentRefundRepository = latePaymentRefundRepository;
        this.payOsClient = payOsClient;
        this.encryptionService = encryptionService;
        this.transactionManager = transactionManager;
        this.clock = clock;
    }

    /**
     * Chi ho 1 khoan hoan tien ve muon. Idempotent: goi lai nhieu lan (job retry moi phut) chi
     * thuc su payout 1 lan - vua kiem tra payosPayoutId == null truoc khi goi, vua dung LAI dung 1
     * idempotencyKey da luu san tu luc ghi dong nay, nen ngay ca khi mat mang giua luc goi PayOS
     * (khong biet lenh da vao hay chua) thi lan goi sau cung khong the chi ho 2 lan.
     *
     * <p>Nem BusinessException(PAY-503-PAYOS_UNAVAILABLE) khi PayOS loi - job bat va thu lai lan
     * quet sau. Truoc khi nem co ghi lai ly do vao dong do (transaction rieng, de khong bi cuon
     * nguoc cung luc nem loi) de doi soat biet dong nay dang vuong gi.
     */
    public void payout(UUID refundId) {
        LatePaymentRefund refund = latePaymentRefundRepository.findById(refundId).orElse(null);
        if (refund == null || refund.getPayosPayoutId() != null) {
            return;
        }
        String accountNumber = encryptionService.decrypt(refund.getPayerAccountNumberEnc());
        PayOsClient.Payout payout;
        try {
            payout = payOsClient.createPayout(refund.getId().toString(), refund.getAmount(),
                    "TaskConnect hoan tien chuyen khoan muon", refund.getPayerBankBin(), accountNumber,
                    refund.getIdempotencyKey());
        } catch (PayOsApiException e) {
            recordFailure(refundId, e.getMessage());
            throw new BusinessException(ErrorCode.PAYOS_UNAVAILABLE);
        }
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            LatePaymentRefund reloaded = latePaymentRefundRepository.findById(refundId).orElse(null);
            if (reloaded != null && reloaded.getPayosPayoutId() == null) {
                reloaded.markRefunded(payout.id(), clock.instant());
            }
        });
        log.info("Da hoan xong khoan tien ve muon: refundId={}, bookingId={}, amount={}, payoutId={}",
                refundId, refund.getBookingId(), refund.getAmount(), payout.id());
    }

    /** Ghi lai ly do that bai cua 1 lan goi PayOS trong transaction RIENG - khong doi trang thai cuoi cua dong do. */
    private void recordFailure(UUID refundId, String error) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            LatePaymentRefund reloaded = latePaymentRefundRepository.findById(refundId).orElse(null);
            if (reloaded != null) {
                reloaded.recordAttemptFailure(error, clock.instant());
            }
        });
    }
}
