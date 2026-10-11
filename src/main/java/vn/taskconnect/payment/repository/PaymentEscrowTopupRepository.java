package vn.taskconnect.payment.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.entity.PaymentEscrowTopup;

/**
 * Truy xuat du lieu bang payment_escrow_topups. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentEscrowTopupRepository extends JpaRepository<PaymentEscrowTopup, UUID> {

    /** Danh sach phien thanh toan chi phi phat sinh cua 1 escrow hold, moi nhat truoc. */
    List<PaymentEscrowTopup> findByEscrowHoldIdOrderByCreatedAtDesc(UUID escrowHoldId);
}
