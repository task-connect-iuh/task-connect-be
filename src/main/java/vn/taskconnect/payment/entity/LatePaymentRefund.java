package vn.taskconnect.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Mot khoan tien chuyen khoan VE MUON cho 1 escrow hold da FAILED, dang cho (hoac da) hoan 100% ve
 * tai khoan nguon - xem V115 ve ly do bang nay phai ton tai. Vong doi rat ngan: tao boi
 * PaymentWebhookService.handleHoldPayment() (trong transaction cua webhook, KHONG goi PayOS o do),
 * roi LatePaymentRefundJob goi PaymentFacadeImpl.payoutLatePaymentRefund() ngoai transaction de chi
 * ho that va gan payosPayoutId.
 *
 * <p>KHONG co cot status: payosPayoutId == null nghia la con no, khac null nghia la xong. Them 1
 * enum status nua chi tao them duong lech trang thai giua 2 cot cung noi 1 viec.
 *
 * <p>KHONG co @Version: khac PaymentEscrowHold (bi ghi dong thoi tu webhook va job quet han), hang
 * nay chi co DUNG MOT nguon ghi sau khi tao - LatePaymentRefundJob, va job do lai idempotent qua
 * kiem tra payosPayoutId == null. Webhook chi INSERT, khong bao gio UPDATE lai.
 */
@Entity
@Table(name = "payment_late_payment_refunds")
public class LatePaymentRefund {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "escrow_hold_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID escrowHoldId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "booking_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID bookingId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "poster_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID posterId;

    @Column(name = "payos_order_code", length = 100, nullable = false, updatable = false)
    private String payosOrderCode;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "amount", nullable = false, updatable = false)
    private long amount;

    @Column(name = "payer_bank_bin", length = 20, nullable = false, updatable = false)
    private String payerBankBin;

    @Column(name = "payer_account_number_enc", nullable = false, updatable = false)
    private byte[] payerAccountNumberEnc;

    @Column(name = "payer_account_name", length = 150, updatable = false)
    private String payerAccountName;

    @Column(name = "idempotency_key", length = 100, nullable = false, updatable = false)
    private String idempotencyKey;

    @Column(name = "payos_payout_id", length = 100)
    private String payosPayoutId;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    protected LatePaymentRefund() {
        // JPA
    }

    /**
     * Ghi nhan 1 khoan tien ve muon can hoan - goi tu webhook, chua chi ho gi ca. idempotencyKey
     * sinh NGAY TAI DAY va khong bao gio doi, de moi lan retry POST /v1/payouts ve sau dung lai
     * dung 1 khoa (xem V115). amount la so tien THAT webhook bao, khong phai heldAmount cua hold.
     */
    public static LatePaymentRefund record(UUID id, UUID escrowHoldId, UUID bookingId, UUID posterId,
            String payosOrderCode, long amount, String payerBankBin, byte[] payerAccountNumberEnc,
            String payerAccountName, String idempotencyKey, Instant now) {
        LatePaymentRefund refund = new LatePaymentRefund();
        refund.id = id;
        refund.escrowHoldId = escrowHoldId;
        refund.bookingId = bookingId;
        refund.posterId = posterId;
        refund.payosOrderCode = payosOrderCode;
        refund.amount = amount;
        refund.payerBankBin = payerBankBin;
        refund.payerAccountNumberEnc = payerAccountNumberEnc;
        refund.payerAccountName = payerAccountName;
        refund.idempotencyKey = idempotencyKey;
        refund.attemptCount = 0;
        refund.createdAt = now;
        refund.updatedAt = now;
        return refund;
    }

    /** Da chi ho PayOS thanh cong - gan ma payout va moc thoi gian, tu day job bo qua dong nay. */
    public void markRefunded(String payosPayoutId, Instant now) {
        this.payosPayoutId = payosPayoutId;
        this.refundedAt = now;
        this.lastError = null;
        this.updatedAt = now;
    }

    /**
     * Mot lan goi PayOS vua that bai - chi tang bo dem va luu ly do de doi soat, KHONG chuyen dong
     * nay sang trang thai cuoi nao ca (job van thu lai lan quet sau, xem Javadoc
     * LatePaymentRefundJob). Cat bot lastError cho khop chieu dai cot.
     */
    public void recordAttemptFailure(String error, Instant now) {
        this.attemptCount += 1;
        this.lastError = error == null || error.length() <= 500 ? error : error.substring(0, 500);
        this.updatedAt = now;
    }

    /** Id noi bo cua khoan hoan nay. */
    public UUID getId() {
        return id;
    }

    /** Id escrow hold da FAILED ma tien nay toi muon cho. */
    public UUID getEscrowHoldId() {
        return escrowHoldId;
    }

    /** Id booking lien quan - sao chep tu hold de doi soat khong phai join. */
    public UUID getBookingId() {
        return bookingId;
    }

    /** Id tai khoan Poster - nguoi nhan lai khoan tien nay. */
    public UUID getPosterId() {
        return posterId;
    }

    /** Ma don hang PayOS cua lan thanh toan muon - UNIQUE, chot idempotency cua ca bang. */
    public String getPayosOrderCode() {
        return payosOrderCode;
    }

    /** So tien phai hoan, don vi dong - dung so THAT da nhan, hoan 100% khong tru phi nen tang. */
    public long getAmount() {
        return amount;
    }

    /** Ma BIN ngan hang nguon de chi ho ve. */
    public String getPayerBankBin() {
        return payerBankBin;
    }

    /** Blob so tai khoan nguon da ma hoa AES-256-GCM. */
    public byte[] getPayerAccountNumberEnc() {
        return payerAccountNumberEnc;
    }

    /** Ten chu tai khoan nguon PayOS tra ve, co the null (PayOS khong bao dam gui). */
    public String getPayerAccountName() {
        return payerAccountName;
    }

    /** Khoa idempotency co dinh dung cho moi lan goi POST /v1/payouts cua dong nay. */
    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    /** Ma payout PayOS, null nghia la chua hoan xong (job con phai thu lai). */
    public String getPayosPayoutId() {
        return payosPayoutId;
    }

    /** So lan da goi PayOS that bai - chi de quan sat/nang muc log, khong dung de bo cuoc. */
    public int getAttemptCount() {
        return attemptCount;
    }

    /** Ly do that bai lan gan nhat, null neu chua that bai lan nao hoac da hoan xong. */
    public String getLastError() {
        return lastError;
    }

    /** Thoi diem ghi nhan khoan tien ve muon nay. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Thoi diem chi ho thanh cong, null neu chua hoan xong. */
    public Instant getRefundedAt() {
        return refundedAt;
    }
}
