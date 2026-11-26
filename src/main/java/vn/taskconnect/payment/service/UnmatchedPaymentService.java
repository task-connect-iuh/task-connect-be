package vn.taskconnect.payment.service;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.payment.entity.UnmatchedPayment;
import vn.taskconnect.payment.entity.UnmatchedPaymentReason;
import vn.taskconnect.payment.entity.UnmatchedPaymentStatus;
import vn.taskconnect.payment.repository.UnmatchedPaymentRepository;

/**
 * Ghi nhan va doi soat cac khoan tien THAT da ve tai khoan thu ho nhung chua vao duoc so sach
 * nghiep vu - xem V146 va {@link UnmatchedPaymentReason}.
 *
 * <p><b>Vi sao REQUIRES_NEW.</b> Mot trong ba truong hop can ghi nhan la "transaction webhook da
 * biet tien ve nhung roi nem loi va roll back". Neu ghi trong transaction dang mo cua webhook, dong
 * ghi nhan se bi roll back cung - dung cai truong hop no ton tai de phuc vu. Vi vay
 * {@link #recordUnmatched} chay trong transaction RIENG, commit doc lap voi ket cuc cua webhook.
 * Day cung la ly do bang khong co FOREIGN KEY tro ve payment_escrow_holds (xem V146).
 *
 * <p>Method nay KHONG duoc nem loi ra ngoai: no la luoi an toan dat trong duong xu ly loi: nem tiep
 * se che mat ngoai le goc ma luong webhook can bao cao. Moi su co khi ghi deu bi ha xuong log.error.
 */
@Service
public class UnmatchedPaymentService {

    private static final Logger log = LoggerFactory.getLogger(UnmatchedPaymentService.class);

    private final UnmatchedPaymentRepository unmatchedPaymentRepository;
    private final AesEncryptionService encryptionService;
    private final Clock clock;

    public UnmatchedPaymentService(UnmatchedPaymentRepository unmatchedPaymentRepository,
            AesEncryptionService encryptionService, Clock clock) {
        this.unmatchedPaymentRepository = unmatchedPaymentRepository;
        this.encryptionService = encryptionService;
        this.clock = clock;
    }

    /**
     * Ghi mot dong vao hang doi doi soat, trong transaction rieng. Idempotent hai lop: kiem tra
     * cap (ma don hang, ly do) truoc, va bat {@link DataIntegrityViolationException} cua chinh
     * UNIQUE do - vi existsBy...+save() la TOCTOU, khong du khi PayOS gui lai webhook that dong
     * thoi.
     *
     * @param payerAccountNumber so tai khoan nguon THO, co the null - duoc ma hoa AES-256-GCM
     *                           truoc khi luu, tuyet doi khong ghi tho vao DB hay log
     * @param detail mo ta ngan ly do ky thuat (vd ten ngoai le da lam roll back), co the null
     * @return dong da ghi, hoac rong neu dong cho cap (ma don hang, ly do) nay da ton tai / ghi loi
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UnmatchedPayment> recordUnmatched(String payosOrderCode, long amount,
            UnmatchedPaymentReason reason, UUID escrowHoldId, String payerBankBin, String payerAccountNumber,
            String payerAccountName, String payloadHash, String detail) {
        if (unmatchedPaymentRepository.findByPayosOrderCodeAndReason(payosOrderCode, reason).isPresent()) {
            return Optional.empty();
        }
        byte[] payerAccountNumberEnc = payerAccountNumber != null ? encryptionService.encrypt(payerAccountNumber)
                : null;
        try {
            UnmatchedPayment saved = unmatchedPaymentRepository.saveAndFlush(UnmatchedPayment.record(
                    UUID.randomUUID(), payosOrderCode, amount, reason, escrowHoldId, payerBankBin,
                    payerAccountNumberEnc, payerAccountName, payloadHash, detail, clock.instant()));
            log.error("TIEN THAT CHUA VAO SO SACH - da ghi vao hang doi doi soat ({}): orderCode={}, amount={}, "
                    + "unmatchedId={}, holdId={}, detail={}", reason, payosOrderCode, amount, saved.getId(),
                    escrowHoldId, detail);
            return Optional.of(saved);
        } catch (DataIntegrityViolationException e) {
            // PayOS gui lai webhook toi THAT dong thoi, ben kia thang UNIQUE truoc - dong da co, du.
            return Optional.empty();
        } catch (RuntimeException e) {
            // Khong duoc nem tiep: method nay nam tren duong xu ly loi, nem se che mat ngoai le goc.
            log.error("TIEN THAT CHUA VAO SO SACH va GHI NHAN CUNG THAT BAI - CAN DOI SOAT TAY NGAY ({}): "
                    + "orderCode={}, amount={}, holdId={}", reason, payosOrderCode, amount, escrowHoldId, e);
            return Optional.empty();
        }
    }

    /** Cac khoan con cho doi soat, cu nhat truoc - dau vao cua hang doi doi soat ben Admin. */
    @Transactional(readOnly = true)
    public List<UnmatchedPayment> findPendingReview() {
        return unmatchedPaymentRepository.findByStatus(UnmatchedPaymentStatus.PENDING_REVIEW,
                Sort.by(Sort.Direction.ASC, "createdAt"));
    }

    /**
     * Admin danh dau da doi soat xong mot khoan. Idempotent: dong da RESOLVED thi khong doi gi nua
     * (khong ghi de ghi chu/nguoi xu ly cua lan truoc).
     *
     * @return true neu lan goi nay that su chuyen trang thai
     */
    @Transactional
    public boolean markResolved(UUID unmatchedPaymentId, UUID adminAccountId, String note) {
        UnmatchedPayment payment = unmatchedPaymentRepository.findById(unmatchedPaymentId).orElse(null);
        if (payment == null || payment.getStatus() == UnmatchedPaymentStatus.RESOLVED) {
            return false;
        }
        payment.markResolved(adminAccountId, note, clock.instant());
        unmatchedPaymentRepository.save(payment);
        return true;
    }
}
