package vn.taskconnect.payment.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.api.EscrowHoldStatus;
import vn.taskconnect.payment.entity.PaymentEscrowHold;

/**
 * Truy xuat du lieu bang payment_escrow_holds. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentEscrowHoldRepository extends JpaRepository<PaymentEscrowHold, UUID> {

    /** Ban ghi tam giu cua 1 booking - UNIQUE(booking_id), toi da 1 ket qua. */
    Optional<PaymentEscrowHold> findByBookingId(UUID bookingId);

    /** Ban ghi tam giu theo ma don hang PayOS - dung boi PaymentWebhookService de xac dinh webhook thuoc hold nao. */
    Optional<PaymentEscrowHold> findByPayosOrderCode(String payosOrderCode);

    /** Toan bo ban ghi con PENDING va da qua expiresAt - dung boi PaymentEscrowExpiryJob. */
    List<PaymentEscrowHold> findByStatusAndExpiresAtBefore(EscrowHoldStatus status, Instant before);

    /** Toan bo ban ghi cua 1 poster theo trang thai - dung cho tong hop trang Overview Poster. */
    List<PaymentEscrowHold> findByPosterIdAndStatus(UUID posterId, EscrowHoldStatus status);

    /** Toan bo ban ghi cua 1 tasker theo trang thai - dung cho tong hop trang Overview Tasker. */
    List<PaymentEscrowHold> findByTaskerIdAndStatus(UUID taskerId, EscrowHoldStatus status);

    /** Ban ghi REFUNDED nhung chua payout xong ve payer_* - dung boi EscrowRefundPayoutJob de quet retry. */
    List<PaymentEscrowHold> findByStatusAndRefundPayosPayoutIdIsNull(EscrowHoldStatus status);

    /**
     * Ban ghi da goi PayOS payout hoan tien (refundPayosPayoutId khac null) nhung CHUA doi chieu
     * xong ket qua that (chua COMPLETED, chua FAILED) - dung boi EscrowRefundPayoutJob.reconcile()
     * de kiem tra PayOS dinh ky, mirror PaymentWithdrawReconciliationJob doi voi PENDING/PROCESSING.
     */
    List<PaymentEscrowHold> findByRefundPayosPayoutIdIsNotNullAndRefundCompletedAtIsNullAndRefundFailureReasonIsNull();
}
