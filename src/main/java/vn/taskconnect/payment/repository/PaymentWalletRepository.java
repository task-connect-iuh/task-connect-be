package vn.taskconnect.payment.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.payment.entity.PaymentWallet;

/**
 * Truy xuat du lieu bang payment_wallets. Chi module Payment duoc inject truc tiep repository
 * nay - module khac phai goi qua PaymentFacade.
 */
public interface PaymentWalletRepository extends JpaRepository<PaymentWallet, UUID> {

    /** Vi cua 1 tai khoan - UNIQUE(account_id), toi da 1 ket qua. Khong khoa - dung cho duong doc (GET wallet). */
    Optional<PaymentWallet> findByAccountId(UUID accountId);

    /**
     * Cung truy van tren nhung khoa dong ngay luc doc (SELECT ... FOR UPDATE, cung pattern voi
     * KycVerificationRepository.findByIdForUpdate) - BAT BUOC dung truoc khi doc balance de
     * quyet dinh tru tien rut (requestWithdrawal), chan 2 yeu cau rut gan dong thoi cung doc
     * duoc balance cu truoc khi ben kia kip commit (TOCTOU) dan den rut vuot so du thuc co.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from PaymentWallet w where w.accountId = :accountId")
    Optional<PaymentWallet> findByAccountIdForUpdate(@Param("accountId") UUID accountId);
}
