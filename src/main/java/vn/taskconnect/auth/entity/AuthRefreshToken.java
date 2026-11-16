package vn.taskconnect.auth.entity;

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
 * Refresh token con hieu luc, luu duoi dang hash. Xem V1__create_auth_tables.sql.
 *
 * <p>Tu V109: moi dong thuoc ve 1 "phien" (sessionId) - dung chung cho ca chuoi token xoay vong tu cung 1 lan dang
 * nhap, kem thong tin thiet bi de man "Thiet bi dang dang nhap" liet ke va dang xuat tung thiet bi. revokedReason
 * phan biet thu hoi do xoay vong (ROTATED) voi thu hoi chu dong, xem AuthService.refresh().
 */
@Entity
@Table(name = "auth_refresh_tokens")
public class AuthRefreshToken {

    /** Ly do thu hoi - khop CHECK ck_auth_refresh_tokens_revoked_reason (V109). */
    public enum RevokedReason {
        /** Da duoc doi sang token moi trong cung phien (refresh). Dem lai len = dau hieu bi danh cap. */
        ROTATED,
        /** Chinh thiet bi do bam dang xuat. */
        LOGOUT,
        /** Bi dang xuat tu thiet bi khac (man Thiet bi dang dang nhap). */
        REMOTE,
        /** Doi/dat lai mat khau - thu hoi moi phien. */
        PASSWORD,
        /** Thu hoi hang loat do phat hien tai su dung token da xoay vong. */
        REUSE
    }

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "session_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "session_started_at", nullable = false, updatable = false)
    private Instant sessionStartedAt;

    @Column(name = "client_app", updatable = false, length = 16)
    private String clientApp;

    @Column(name = "device_name", updatable = false, length = 120)
    private String deviceName;

    @Column(name = "user_agent", updatable = false, length = 512)
    private String userAgent;

    @Column(name = "ip_address", updatable = false, length = 64)
    private String ipAddress;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoked_reason", length = 16)
    private RevokedReason revokedReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuthRefreshToken() {
        // JPA
    }

    /** Token mo dau 1 phien moi khong kem thong tin thiet bi (giu cho cac test cu) - sessionId = id. */
    public AuthRefreshToken(UUID id, UUID accountId, String tokenHash, Instant expiresAt, Instant createdAt) {
        this(id, accountId, id, createdAt, null, null, null, null, tokenHash, expiresAt, createdAt);
    }

    /** Token day du thong tin phien/thiet bi - dung cho moi duong cap token tu V109. */
    public AuthRefreshToken(UUID id, UUID accountId, UUID sessionId, Instant sessionStartedAt, String clientApp,
            String deviceName, String userAgent, String ipAddress, String tokenHash, Instant expiresAt,
            Instant createdAt) {
        this.id = id;
        this.accountId = accountId;
        this.sessionId = sessionId;
        this.sessionStartedAt = sessionStartedAt;
        this.clientApp = clientApp;
        this.deviceName = deviceName;
        this.userAgent = userAgent;
        this.ipAddress = ipAddress;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    /** Thu hoi do xoay vong - giu nguyen hanh vi cu cua revoke(now) truoc V109. */
    public void revoke(Instant now) {
        revoke(now, RevokedReason.ROTATED);
    }

    /** Thu hoi kem ly do; da thu hoi roi thi giu nguyen ly do dau tien. */
    public void revoke(Instant now, RevokedReason reason) {
        if (this.revokedAt != null) {
            return;
        }
        this.revokedAt = now;
        this.revokedReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public Instant getSessionStartedAt() {
        return sessionStartedAt;
    }

    public String getClientApp() {
        return clientApp;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public RevokedReason getRevokedReason() {
        return revokedReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
