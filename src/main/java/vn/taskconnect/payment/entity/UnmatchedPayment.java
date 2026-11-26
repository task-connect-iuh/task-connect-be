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

/**
 * Mot khoan tien THAT da ve tai khoan thu ho cua nen tang nhung chua dua duoc vao so sach nghiep vu
 * - xem V146 ve ly do bang nay phai ton tai va ve ba {@link UnmatchedPaymentReason}.
 *
 * <p>Dong nay duoc ghi trong mot TRANSACTION RIENG (REQUIRES_NEW, xem
 * {@code UnmatchedPaymentService}) de no song sot qua chinh cai roll back cua transaction webhook da
 * sinh ra no.
 *
 * <p>KHONG luu so tai khoan nguon tho: {@code payerAccountNumberEnc} la blob AES-256-GCM
 * (EncryptionService), cung quy tac voi {@link PaymentEscrowHold}.
 */
@Entity
@Table(name = "payment_unmatched_payments")
public class UnmatchedPayment {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "payos_order_code", length = 100, nullable = false, updatable = false)
    private String payosOrderCode;

    @JdbcTypeCode(SqlTypes.BIGINT)
    @Column(name = "amount", nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", length = 32, nullable = false, updatable = false)
    private UnmatchedPaymentReason reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private UnmatchedPaymentStatus status;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "escrow_hold_id", columnDefinition = "BINARY(16)", updatable = false)
    private UUID escrowHoldId;

    @Column(name = "payer_bank_bin", length = 20, updatable = false)
    private String payerBankBin;

    @Column(name = "payer_account_number_enc", updatable = false)
    private byte[] payerAccountNumberEnc;

    @Column(name = "payer_account_name", length = 150, updatable = false)
    private String payerAccountName;

    @Column(name = "payload_hash", length = 64, updatable = false)
    private String payloadHash;

    @Column(name = "detail", length = 500, updatable = false)
    private String detail;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "resolved_by", columnDefinition = "BINARY(16)")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UnmatchedPayment() {
        // JPA
    }

    /**
     * Ghi nhan mot khoan tien chua dinh danh. {@code escrowHoldId} co the null (truong hop
     * {@link UnmatchedPaymentReason#NO_DESTINATION} - khong tra cuu ra ban ghi nao), cac truong
     * {@code payer*} cung co the null vi PayOS khong bao dam gui kem thong tin tai khoan nguon -
     * chinh viec thieu chung la mot trong ba ly do sinh ra dong nay.
     *
     * @param detail mo ta ngan (loai ngoai le/ma loi) de Admin biet tai sao khoan nay bi treo, bi
     *               cat bot cho khop chieu dai cot
     */
    public static UnmatchedPayment record(UUID id, String payosOrderCode, long amount,
            UnmatchedPaymentReason reason, UUID escrowHoldId, String payerBankBin, byte[] payerAccountNumberEnc,
            String payerAccountName, String payloadHash, String detail, Instant now) {
        UnmatchedPayment payment = new UnmatchedPayment();
        payment.id = id;
        payment.payosOrderCode = payosOrderCode;
        payment.amount = amount;
        payment.reason = reason;
        payment.status = UnmatchedPaymentStatus.PENDING_REVIEW;
        payment.escrowHoldId = escrowHoldId;
        payment.payerBankBin = payerBankBin;
        payment.payerAccountNumberEnc = payerAccountNumberEnc;
        payment.payerAccountName = payerAccountName;
        payment.payloadHash = payloadHash;
        payment.detail = truncate(detail);
        payment.createdAt = now;
        payment.updatedAt = now;
        return payment;
    }

    /**
     * Admin da doi soat xong khoan nay. Idempotent o tang goi (chi goi khi status con
     * PENDING_REVIEW, xem UnmatchedPaymentService) - khong tu quay ve PENDING_REVIEW bao gio.
     */
    public void markResolved(UUID adminAccountId, String note, Instant now) {
        this.status = UnmatchedPaymentStatus.RESOLVED;
        this.resolvedBy = adminAccountId;
        this.resolutionNote = truncate(note);
        this.resolvedAt = now;
        this.updatedAt = now;
    }

    private static String truncate(String text) {
        if (text == null || text.length() <= 500) {
            return text;
        }
        return text.substring(0, 500);
    }

    /** Id noi bo cua khoan tien chua dinh danh nay. */
    public UUID getId() {
        return id;
    }

    /** Ma don hang PayOS - diem tra cuu chinh khi doi soat tren cong PayOS. */
    public String getPayosOrderCode() {
        return payosOrderCode;
    }

    /** So tien THAT webhook bao, don vi dong. */
    public long getAmount() {
        return amount;
    }

    /** Ly do khoan tien nay khong vao duoc so sach - xem UnmatchedPaymentReason. */
    public UnmatchedPaymentReason getReason() {
        return reason;
    }

    /** Con cho doi soat hay da xu ly xong. */
    public UnmatchedPaymentStatus getStatus() {
        return status;
    }

    /** Ban ghi tam giu lien quan, null neu webhook khong khop duoc dich nao. */
    public UUID getEscrowHoldId() {
        return escrowHoldId;
    }

    /** Ma BIN ngan hang nguon, null neu PayOS khong gui kem. */
    public String getPayerBankBin() {
        return payerBankBin;
    }

    /** Blob so tai khoan nguon da ma hoa AES-256-GCM, null neu PayOS khong gui kem. */
    public byte[] getPayerAccountNumberEnc() {
        return payerAccountNumberEnc;
    }

    /** Ten chu tai khoan nguon, null neu PayOS khong gui kem. */
    public String getPayerAccountName() {
        return payerAccountName;
    }

    /** SHA-256 cua phan data webhook - doi chieu lai hang trong payment_webhook_events. */
    public String getPayloadHash() {
        return payloadHash;
    }

    /** Mo ta ngan ly do ky thuat (vd ten ngoai le da lam roll back). */
    public String getDetail() {
        return detail;
    }

    /** Ghi chu xu ly cua Admin, null neu chua xu ly. */
    public String getResolutionNote() {
        return resolutionNote;
    }

    /** Tai khoan Admin da xu ly, null neu chua xu ly. */
    public UUID getResolvedBy() {
        return resolvedBy;
    }

    /** Thoi diem xu ly xong, null neu chua xu ly. */
    public Instant getResolvedAt() {
        return resolvedAt;
    }

    /** Thoi diem ghi nhan khoan tien nay. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
