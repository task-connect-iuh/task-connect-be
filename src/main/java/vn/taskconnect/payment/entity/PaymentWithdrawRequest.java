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
 * logic goi PayOS tu Checkpoint 7 (PaymentFacadeImpl.requestWithdrawal(),
 * PaymentWithdrawReconciliationJob). idempotencyKey UNIQUE theo accountId - client goi lai cung
 * key (mat mang/timeout) phai tra ve ket qua cua lan dau, khong tao yeu cau moi.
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
        request.status = WithdrawRequestStatus.PENDING;
        request.createdAt = now;
        return request;
    }

    /**
     * Goi PayOS thanh cong - PENDING -> PROCESSING, gan payosPayoutId de doi soat sau (xem
     * PaymentWithdrawReconciliationJob). Nem IllegalStateException neu khong dang PENDING.
     */
    public void markProcessing(String payosPayoutId, Instant now) {
        if (status != WithdrawRequestStatus.PENDING) {
            throw new IllegalStateException("Yeu cau rut tien " + id + " khong o trang thai PENDING.");
        }
        this.status = WithdrawRequestStatus.PROCESSING;
        this.payosPayoutId = payosPayoutId;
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
     * That bai - tu PENDING (goi PayOS loi ngay) hoac PROCESSING (doi soat xac nhan payout bi
     * tu choi/huy) deu chuyen sang FAILED, ghi lai ly do.
     */
    public void markFailed(String failureReason, Instant now) {
        this.status = WithdrawRequestStatus.FAILED;
        this.failureReason = failureReason;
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
