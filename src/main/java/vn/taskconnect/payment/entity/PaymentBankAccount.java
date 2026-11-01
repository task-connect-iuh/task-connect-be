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
import vn.taskconnect.payment.api.BankAccountStatus;

/**
 * Mot tai khoan ngan hang Tasker lien ket de rut tien qua PayOS (payment_bank_accounts) - xem
 * V66. Noi logic xac thuc ten chu tai khoan tu Checkpoint 7 (UserFacade.findVerifiedIdentity(),
 * xem PaymentFacadeImpl.linkBankAccount()). bankAccountNumberEnc ma hoa AES-256-GCM
 * (AesEncryptionService dung chung voi CCCD), bankAccountNumberHash (SHA-256 cua so tho) dung
 * chong lien ket trung vi IV random moi lan ma hoa nen khong UNIQUE truc tiep duoc tren cot _enc.
 */
@Entity
@Table(name = "payment_bank_accounts")
public class PaymentBankAccount {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "bank_bin", nullable = false, length = 20, updatable = false)
    private String bankBin;

    @Column(name = "bank_account_number_enc", nullable = false, updatable = false)
    private byte[] bankAccountNumberEnc;

    @Column(name = "bank_account_number_hash", nullable = false, length = 64, updatable = false)
    private String bankAccountNumberHash;

    @Column(name = "account_holder_name", nullable = false, length = 150)
    private String accountHolderName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BankAccountStatus status;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentBankAccount() {
        // JPA
    }

    /** Tao 1 lien ket tai khoan ngan hang moi - luon bat dau PENDING_VERIFICATION, chua xac thuc ten. */
    public static PaymentBankAccount pendingVerification(UUID id, UUID accountId, String bankBin,
            byte[] bankAccountNumberEnc, String bankAccountNumberHash, String accountHolderName, Instant now) {
        PaymentBankAccount account = new PaymentBankAccount();
        account.id = id;
        account.accountId = accountId;
        account.bankBin = bankBin;
        account.bankAccountNumberEnc = bankAccountNumberEnc;
        account.bankAccountNumberHash = bankAccountNumberHash;
        account.accountHolderName = accountHolderName;
        account.status = BankAccountStatus.PENDING_VERIFICATION;
        account.createdAt = now;
        account.updatedAt = now;
        return account;
    }

    /** Ten nhap khop fullNameOnId da KYC VERIFIED - PENDING_VERIFICATION -> VERIFIED. */
    public void verify(Instant now) {
        this.status = BankAccountStatus.VERIFIED;
        this.verifiedAt = now;
        this.updatedAt = now;
    }

    /** Ten nhap KHONG khop fullNameOnId da KYC VERIFIED - PENDING_VERIFICATION -> REJECTED. */
    public void reject(Instant now) {
        this.status = BankAccountStatus.REJECTED;
        this.updatedAt = now;
    }

    /** Id noi bo cua lien ket nay. */
    public UUID getId() {
        return id;
    }

    /** Id tai khoan so huu lien ket nay. */
    public UUID getAccountId() {
        return accountId;
    }

    /** Ma BIN ngan hang theo chuan PayOS. */
    public String getBankBin() {
        return bankBin;
    }

    /** Blob so tai khoan da ma hoa AES-256-GCM. */
    public byte[] getBankAccountNumberEnc() {
        return bankAccountNumberEnc;
    }

    /** Hash SHA-256 cua so tai khoan tho, dung chong lien ket trung. */
    public String getBankAccountNumberHash() {
        return bankAccountNumberHash;
    }

    /** Ten chu tai khoan PayOS tra ve luc lookup. */
    public String getAccountHolderName() {
        return accountHolderName;
    }

    /** Trang thai hien tai. */
    public BankAccountStatus getStatus() {
        return status;
    }

    /** Thoi diem xac thuc thanh cong, null neu chua xac thuc. */
    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    /** Thoi diem tao, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
