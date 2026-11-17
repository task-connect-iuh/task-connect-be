package vn.taskconnect.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Buoc 2 cua dang nhap bang mat khau tren tai khoan bat xac thuc hai lop (V109) - dung mat khau xong chua cap
 * token, tao 1 thu thach + gui OTP qua email; FE gui lai challenge token + OTP de doi lay token that. Xem
 * AuthService.login()/verifyLoginChallenge()/resendLoginChallenge().
 */
@Entity
@Table(name = "auth_login_challenges")
public class AuthLoginChallenge {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "challenge_hash", nullable = false, updatable = false)
    private String challengeHash;

    @Column(name = "otp_hash", nullable = false)
    private String otpHash;

    @Column(name = "otp_sent_at", nullable = false)
    private Instant otpSentAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuthLoginChallenge() {
        // JPA
    }

    public AuthLoginChallenge(UUID id, UUID accountId, String challengeHash, String otpHash, Instant expiresAt,
            Instant now) {
        this.id = id;
        this.accountId = accountId;
        this.challengeHash = challengeHash;
        this.otpHash = otpHash;
        this.otpSentAt = now;
        this.expiresAt = expiresAt;
        this.attemptCount = 0;
        this.createdAt = now;
    }

    /** Het han hoac da dung/bi dot thi khong con dung duoc nua. */
    public boolean isUsable(Instant now) {
        return usedAt == null && expiresAt.isAfter(now);
    }

    /** Gui lai ma: thay OTP, reset so lan sai va gia han them 1 chu ky OTP. */
    public void reissueOtp(String newOtpHash, Instant newExpiresAt, Instant now) {
        this.otpHash = newOtpHash;
        this.otpSentAt = now;
        this.expiresAt = newExpiresAt;
        this.attemptCount = 0;
    }

    /**
     * Nhap sai 1 lan. Dat nguong thi dot luon thu thach (markUsed) - nguoi dung phai dang nhap lai bang mat khau.
     *
     * @return true neu thu thach vua bi dot
     */
    public boolean registerFailedAttempt(Instant now, int maxAttempts) {
        attemptCount++;
        if (attemptCount >= maxAttempts) {
            usedAt = now;
            return true;
        }
        return false;
    }

    /** Danh dau da dung (xac minh thanh cong). */
    public void markUsed(Instant now) {
        this.usedAt = now;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public Instant getOtpSentAt() {
        return otpSentAt;
    }
}
