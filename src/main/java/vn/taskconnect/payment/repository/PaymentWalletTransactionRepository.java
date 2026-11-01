package vn.taskconnect.payment.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.entity.PaymentWalletTransaction;

/**
 * Truy xuat du lieu bang payment_wallet_transactions (append-only). Chi module Payment duoc
 * inject truc tiep repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentWalletTransactionRepository extends JpaRepository<PaymentWalletTransaction, UUID> {

    /** Lich su giao dich cua 1 vi, moi nhat truoc - dung cho man "Vi cua toi". */
    List<PaymentWalletTransaction> findByWalletIdOrderByCreatedAtDesc(UUID walletId);
}
