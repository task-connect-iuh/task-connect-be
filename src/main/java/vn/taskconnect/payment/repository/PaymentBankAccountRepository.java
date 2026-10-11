package vn.taskconnect.payment.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.entity.PaymentBankAccount;

/**
 * Truy xuat du lieu bang payment_bank_accounts. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentBankAccountRepository extends JpaRepository<PaymentBankAccount, UUID> {

    /** Danh sach tai khoan ngan hang da lien ket cua 1 tai khoan. */
    List<PaymentBankAccount> findByAccountId(UUID accountId);
}
