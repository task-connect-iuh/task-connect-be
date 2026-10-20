package vn.taskconnect.payment.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.api.EscrowTopupStatus;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;

/**
 * Truy xuat du lieu bang payment_escrow_topups. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentEscrowTopupRepository extends JpaRepository<PaymentEscrowTopup, UUID> {

    /** Danh sach phien thanh toan chi phi phat sinh cua 1 escrow hold, moi nhat truoc. */
    List<PaymentEscrowTopup> findByEscrowHoldIdOrderByCreatedAtDesc(UUID escrowHoldId);

    /** Phien dang PENDING gan nhat cua 1 escrow hold (toi da 1 dong thuc te, bao ve boi uq_payment_escrow_topups_pending - xem V79), rong neu khong co. */
    Optional<PaymentEscrowTopup> findFirstByEscrowHoldIdAndStatusOrderByCreatedAtDesc(UUID escrowHoldId,
            EscrowTopupStatus status);

    /** Tra ve dung 1 phien theo payosOrderCode - PaymentWebhookService dung de khop webhook voi phien topup tuong ung (khac escrow hold lan dau). */
    Optional<PaymentEscrowTopup> findByPayosOrderCode(String payosOrderCode);

    /**
     * Phien topup moi nhat cua 1 escrow hold, BAT KE trang thai - dung de Task module biet lan
     * "Nap" gan nhat da het han (status FAILED) hay chua, xem
     * BookingFacadeImpl.getEscrowBreakdown()/TaskExtraCostService.buildSummary() (Checkpoint,
     * dong OPEN-QUESTIONS.md "Het han thanh toan chi phi phat sinh").
     */
    Optional<PaymentEscrowTopup> findFirstByEscrowHoldIdOrderByCreatedAtDesc(UUID escrowHoldId);

    /** Danh sach phien topup PENDING da qua han - dung cho PaymentEscrowTopupExpiryJob. */
    List<PaymentEscrowTopup> findByStatusAndExpiresAtBefore(EscrowTopupStatus status, Instant before);
}
