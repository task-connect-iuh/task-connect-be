package vn.taskconnect.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Thiet bi da tung dang nhap thanh cong vao 1 tai khoan (V110) - xem AuthNewDeviceDetector. */
@Entity
@Table(name = "auth_known_devices")
public class AuthKnownDevice {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    // Cot DB la CHAR(64) (SHA-256 hex, do dai co dinh, xem V110) - phai khai bao CHAR de ddl-auto=validate khop.
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "device_key", nullable = false, updatable = false, length = 64)
    private String deviceKey;

    @Column(name = "label", nullable = false, updatable = false, length = 160)
    private String label;

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    private Instant firstSeenAt;

    protected AuthKnownDevice() {
        // JPA
    }

    public AuthKnownDevice(UUID id, UUID accountId, String deviceKey, String label, Instant firstSeenAt) {
        this.id = id;
        this.accountId = accountId;
        this.deviceKey = deviceKey;
        this.label = label;
        this.firstSeenAt = firstSeenAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getDeviceKey() {
        return deviceKey;
    }

    public String getLabel() {
        return label;
    }

    public Instant getFirstSeenAt() {
        return firstSeenAt;
    }
}
