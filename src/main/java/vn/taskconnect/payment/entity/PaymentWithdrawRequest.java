package vn.taskconnect.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.payment.api.WithdrawRequestStatus;

/**
 * Mot yeu cau rut tien Tasker qua PayOS payout API (payment_withdraw_requests) - xem V67. Noi
 * logic goi PayOS tu Checkpoint 7 (PaymentFacadeImpl.payoutReleasedEarnings(),
 * PaymentWithdrawReconciliationJob). idempotencyKey UNIQUE theo accountId - goi lai dung key
 * (mat mang/timeout) phai tra ve ket qua cua lan dau, khong tao yeu cau moi.
 *
 * <p>Checkpoint 9 (quyet dinh nguoi dung) - them retryCount/nextRetryAt de PaymentPayoutRetryJob
 * tu dong thu lai payout PayOS loi theo lich co dinh (xem PayoutRetryPolicy), KHONG hoan lai
 * balance ngay lan dau loi (van PENDING trong luc dang thu lai) - chi hoan lai that su khi het
 * nguong so lan thu (markFailed()). Sau khi FAILED, Tasker co the chu dong kich hoat lai qua
 * {@link #reopenForRetry} (PaymentFacade.retryFailedPayout(), KHONG the tu chon so tien/tai
 * khoan khac - luon dung so tien/tai khoan cua chinh yeu cau nay, tranh tro thanh "rut tien tu do"
 * gan voi dinh nghia vi dien tu).
 *
 * <p>Addendum (bao cao nguoi dung - retry 6/6 lan deu loi 606 "Idempotency key da ton tai", xem
 * V85) - payosAttemptKey TACH RIENG khoi id/idempotencyKey, la UUID thuc su gui PayOS qua header
 * x-idempotency-key (PaymentFacadeImpl.attemptPayout()). 6 lan thu TU DONG trong 1 chu ky (PENDING,
 * attempt 1..6) dung CHUNG 1 payosAttemptKey (dung muc dich idempotent that: PayOS tra loi an toan
 * "da xu ly" neu 1 lan truoc that ra da toi noi ma minh mat ket noi khong biet). Nhung reopenForRetry()
 * (Tasker chu dong "Thu lai" sau khi FAILED han) PHAI sinh payosAttemptKey MOI - neu giu nguyen
 * UUID cu va key do da tung toi PayOS tu chu ky truoc, moi lan thu trong chu ky moi se bi PayOS tu
 * choi 606 vinh vien, khong co cach nao thoat.
 */
@Entity
@Table(name = "payment_withdraw_requests")
public class PaymentWithdrawRequest {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "wallet_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID walletId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "bank_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID bankAccountId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "amount", nullable = false, updatable = false)
    private long amount;

    @Column(name = "idempotency_key", nullable = false, length = 100, updatable = false)
    private String idempotencyKey;

    @Column(name = "payos_payout_id", length = 100)
    private String payosPayoutId;

    @Column(name = "payos_attempt_key", nullable = false, length = 36)
    private String payosAttemptKey;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private WithdrawRequestStatus status;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected PaymentWithdrawRequest() {
        // JPA
    }

    /** Tao 1 yeu cau rut tien moi - luon bat dau PENDING, gia dinh balance da bi tru/giu cho ngay truoc do. */
    public static PaymentWithdrawRequest pending(UUID id, UUID walletId, UUID bankAccountId, UUID accountId,
            long amount, String idempotencyKey, Instant now) {
        PaymentWithdrawRequest request = new PaymentWithdrawRequest();
        request.id = id;
        request.walletId = walletId;
        request.bankAccountId = bankAccountId;
        request.accountId = accountId;
        request.amount = amount;
        request.idempotencyKey = idempotencyKey;
        request.payosAttemptKey = id.toString();
        request.status = WithdrawRequestStatus.PENDING;
        request.retryCount = 0;
        request.createdAt = now;
        return request;
    }

    /**
     * Goi PayOS thanh cong - PENDING -> PROCESSING, gan payosPayoutId de doi soat sau (xem
     * PaymentWithdrawReconciliationJob). Xoa lich retry (khong con can). Nem
     * IllegalStateException neu khong dang PENDING.
     */
    public void markProcessing(String payosPayoutId, Instant now) {
        if (status != WithdrawRequestStatus.PENDING) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong o trang thai PENDING.");
        }
        this.status = WithdrawRequestStatus.PROCESSING;
        this.payosPayoutId = payosPayoutId;
        this.nextRetryAt = null;
    }

    /** PayOS xac nhan payout da hoan tat - PROCESSING -> COMPLETED. Nem IllegalStateException neu khong dang PROCESSING. */
    public void markCompleted(Instant now) {
        if (status != WithdrawRequestStatus.PROCESSING) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong o trang thai PROCESSING.");
        }
        this.status = WithdrawRequestStatus.COMPLETED;
        this.completedAt = now;
    }

    /**
     * That bai HAN - tu PENDING (het nguong so lan thu, xem PayoutRetryPolicy) hoac PROCESSING
     * (doi soat xac nhan payout bi tu choi/huy) deu chuyen sang FAILED, ghi lai ly do, xoa lich
     * retry. Day la diem balance THAT SU duoc hoan lai (goi boi PaymentFacadeImpl/
     * PaymentPayoutRetryJob truoc khi goi method nay) - cac lan thu lai that bai TRUOC do (con
     * duoi nguong) KHONG goi method nay, chi goi scheduleRetry().
     */
    public void markFailed(String failureReason, Instant now) {
        this.status = WithdrawRequestStatus.FAILED;
        this.failureReason = failureReason;
        this.nextRetryAt = null;
        this.completedAt = now;
    }

    /**
     * Ghi nhan 1 lan thu payout PayOS that bai nhung VAN con duoi nguong so lan thu - KHONG doi
     * status (van PENDING, balance KHONG hoan lai, dang "trong qua trinh thu lai"). Nem
     * IllegalStateException neu khong dang PENDING.
     */
    public void scheduleRetry(String failureReason, int retryCount, Instant nextRetryAt) {
        if (status != WithdrawRequestStatus.PENDING) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong o trang thai PENDING.");
        }
        this.failureReason = failureReason;
        this.retryCount = retryCount;
        this.nextRetryAt = nextRetryAt;
    }

    /**
     * Tasker chu dong kich hoat lai 1 yeu cau da FAILED han (het nguong tu dong) - FAILED ->
     * PENDING, reset retryCount/nextRetryAt de bat dau 1 chu ky thu moi, giu NGUYEN amount/
     * bankAccountId cua chinh yeu cau nay (KHONG cho chon lai - xem Javadoc class). Caller
     * (PaymentFacadeImpl.retryFailedPayout()) phai tru lai balance TRUOC khi goi method nay (giu
     * cho lai, cung tinh than voi luc tao yeu cau lan dau). Nem IllegalStateException neu khong
     * dang FAILED.
     */
    public void reopenForRetry(Instant now) {
        if (status != WithdrawRequestStatus.FAILED) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong o trang thai FAILED.");
        }
        this.status = WithdrawRequestStatus.PENDING;
        this.retryCount = 0;
        this.nextRetryAt = null;
        this.failureReason = null;
        this.completedAt = null;
        // Sinh key MOI cho chu ky retry nay - xem Javadoc class ve ly do (key cu co the da "chay"
        // o PayOS tu chu ky truoc, gay 606 vinh vien neu dung lai).
        this.payosAttemptKey = UUID.randomUUID().toString();
    }

    /**
     * Giam amount do bi tru vao no hoan tien khieu nai qua han (ComplaintFacadeImpl.
     * applyPayoutTowardRefundDebt(), goi tu PaymentFacadeImpl.payoutReleasedEarnings()) - CHI goi
     * 1 LAN DUY NHAT ngay truoc lan goi PayOS dau tien (retryCount == 0, con PENDING), KHONG goi
     * lai cho cac lan retry sau (PayOS idempotency dua tren amount cung payosAttemptKey - doi
     * amount giua cac lan retry se pha vo tinh idempotent that). Nem IllegalStateException neu
     * khong con dung dieu kien do.
     */
    public void reduceForRefundDebt(long newAmount) {
        if (status != WithdrawRequestStatus.PENDING || retryCount > 0) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong the giam amount luc nay.");
        }
        this.amount = newAmount;
    }

    /**
     * Toan bo amount da bi tru het vao no hoan tien (con lai 0) - PENDING -> COMPLETED truc tiep,
     * KHONG qua PROCESSING vi khong co lan goi PayOS nao (khong co gi chi cho Tasker ky nay). Nem
     * IllegalStateException neu khong dang PENDING.
     */
    public void markCompletedWithoutPayout(Instant now) {
        if (status != WithdrawRequestStatus.PENDING) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong o trang thai PENDING.");
        }
        this.status = WithdrawRequestStatus.COMPLETED;
        this.completedAt = now;
    }

    /** Id noi bo cua yeu cau nay. */
    public UUID getId() {
        return id;
    }

    /** Id vi Tasker lien quan. */
    public UUID getWalletId() {
        return walletId;
    }

    /** Id tai khoan ngan hang dich den. */
    public UUID getBankAccountId() {
        return bankAccountId;
    }

    /** Id tai khoan Tasker - dung lam khoa UNIQUE idempotency cung idempotencyKey. */
    public UUID getAccountId() {
        return accountId;
    }

    /** So tien rut, don vi dong. */
    public long getAmount() {
        return amount;
    }

    /** Khoa idempotency client gui kem - UNIQUE theo accountId. */
    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    /** Ma payout PayOS tra ve sau khi goi thanh cong, null neu chua goi/chua co. */
    public String getPayosPayoutId() {
        return payosPayoutId;
    }

    /**
     * UUID gui PayOS qua header x-idempotency-key cho CHU KY retry hien tai (6 lan tu dong dung
     * chung 1 gia tri) - KHAC id/idempotencyKey, xem Javadoc class.
     */
    public String getPayosAttemptKey() {
        return payosAttemptKey;
    }

    /** So lan da thu goi PayOS, ke ca lan dau - xem PayoutRetryPolicy. */
    public int getRetryCount() {
        return retryCount;
    }

    /** Moc gio PaymentPayoutRetryJob se nhat len de thu lai, null neu khong co lich (chua tung loi, hoac da xong/da FAILED han). */
    public Instant getNextRetryAt() {
        return nextRetryAt;
    }

    /** Trang thai hien tai. */
    public WithdrawRequestStatus getStatus() {
        return status;
    }

    /** Ly do that bai, null neu khong that bai. */
    public String getFailureReason() {
        return failureReason;
    }

    /** Thoi diem tao, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem hoan tat (COMPLETED hoac FAILED), null neu con PENDING/PROCESSING. */
    public Instant getCompletedAt() {
        return completedAt;
    }
}
