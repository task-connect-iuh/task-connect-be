package vn.taskconnect.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.entity.LatePaymentRefund;

/**
 * Truy xuat du lieu bang payment_late_payment_refunds. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface LatePaymentRefundRepository extends JpaRepository<LatePaymentRefund, UUID> {

    /**
     * Khoan hoan tien ve muon theo ma don hang PayOS - UNIQUE(payos_order_code), toi da 1 ket qua.
     * Dung boi PaymentWebhookService de khong ghi 2 dong cho cung 1 webhook duoc PayOS gui lai.
     */
    Optional<LatePaymentRefund> findByPayosOrderCode(String payosOrderCode);

    /** Cac khoan chua chi ho xong - dung boi LatePaymentRefundJob de quet retry, cu nhat truoc. */
    List<LatePaymentRefund> findByPayosPayoutIdIsNullOrderByCreatedAtAsc();
}
