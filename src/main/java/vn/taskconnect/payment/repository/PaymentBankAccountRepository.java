package vn.taskconnect.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.payment.api.BankAccountStatus;
import vn.taskconnect.payment.entity.PaymentBankAccount;

/**
 * Truy xuat du lieu bang payment_bank_accounts. Chi module Payment duoc inject truc tiep
 * repository nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentBankAccountRepository extends JpaRepository<PaymentBankAccount, UUID> {

    /** Danh sach tai khoan ngan hang da lien ket cua 1 tai khoan, moi nhat truoc. */
    List<PaymentBankAccount> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    /** Kiem tra so huu truoc khi dung lam dich den rut tien - tranh Tasker A rut vao tai khoan cua Tasker B. */
    Optional<PaymentBankAccount> findByIdAndAccountId(UUID id, UUID accountId);

    /** Co it nhat 1 tai khoan VERIFIED khong - dung cho gate "phai lien ket tai khoan truoc khi nhan viec" (Checkpoint 8). */
    boolean existsByAccountIdAndStatus(UUID accountId, BankAccountStatus status);
}
