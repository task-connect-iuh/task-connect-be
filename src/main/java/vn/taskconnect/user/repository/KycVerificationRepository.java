package vn.taskconnect.user.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.entity.KycVerification;

/**
 * Truy xuat du lieu bang user_kyc_verifications. Chi module User duoc inject truc tiep
 * repository nay - module khac phai goi qua UserFacade.
 */
public interface KycVerificationRepository extends JpaRepository<KycVerification, UUID> {

    /**
     * Lan nop gan nhat cua mot tai khoan - khong co UNIQUE tren account_id (cho phep nop
     * lai sau khi bi tu choi), nen ban ghi nay la trang thai xac minh hien hanh cua tai khoan.
     */
    Optional<KycVerification> findFirstByAccountIdOrderBySubmittedAtDesc(UUID accountId);

    /**
     * Lan nop VERIFIED gan nhat (khac findFirstByAccountIdOrderBySubmittedAtDesc - ham do tra ve
     * ban ghi MOI NHAT du dang trang thai nao, co the la 1 lan nop lai dang VERIFYING/REJECTED
     * sau khi da tung VERIFIED truoc do). Dung boi UserFacade.findVerifiedIdentity() de lay dung
     * fullNameOnId cua lan xac minh THANH CONG gan nhat, khong bi anh huong boi lan nop lai chua
     * duoc xu ly.
     */
    Optional<KycVerification> findFirstByAccountIdAndStatusOrderBySubmittedAtDesc(UUID accountId, KycStatus status);

    /**
     * Hang doi duyet cho Admin - moi lan nop la 1 dong rieng (khong UNIQUE tren account_id,
     * xem KycVerification javadoc) nen loc thang theo status la du, khong can gom nhom theo
     * tai khoan. Cu chua sap xep truoc, xem KycVerificationService.listForReview.
     */
    Page<KycVerification> findByStatus(KycStatus status, Pageable pageable);

    /**
     * Dung rieng cho requirePendingReview() trong KycVerificationService: khoa dong ngay
     * luc doc (SELECT ... FOR UPDATE) de chan race condition khi Admin duyet/tu choi va
     * chinh chu tu huy dung luc gan nhu dong thoi - dung pattern voi
     * AuthRefreshTokenRepository.findByTokenHashForUpdate(). Khong co khoa nay, ca hai giao
     * dich co the cung doc duoc status dang VERIFYING truoc khi ben kia kip commit, dan den
     * ca hai cung ghi thanh cong thay vi dung 1 ben thang.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select k from KycVerification k where k.id = :id")
    Optional<KycVerification> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Lan nop KYC gan nhat cua tung tai khoan trong danh sach - dung cho trang duyet chung
     * chi cua Admin (badge "Da xac thuc KYC" ben canh ten tai khoan, xem
     * TaskerSkillService.listCertificationsForReview) de biet truoc trang thai KYC ma khong
     * phai bam vao tung dong. Ban theo lo cua findFirstByAccountIdOrderBySubmittedAtDesc,
     * tranh N+1 tren mot trang co the toi 100 dong.
     */
    @Query("select k from KycVerification k where k.accountId in :accountIds and k.submittedAt = "
            + "(select max(k2.submittedAt) from KycVerification k2 where k2.accountId = k.accountId)")
    List<KycVerification> findLatestByAccountIdIn(@Param("accountIds") List<UUID> accountIds);
}
