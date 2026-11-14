package vn.taskconnect.admin.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 1 dong lich su thay doi cua 1 SystemParameter - ghi moi lan AdminFacadeImpl.updateSystemParameter() thanh cong. */
@Entity
@Table(name = "system_parameter_changes")
public class SystemParameterChange {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "param_key", nullable = false, updatable = false, length = 64)
    private String paramKey;

    @Column(name = "old_value", updatable = false)
    private BigDecimal oldValue;

    @Column(name = "new_value", nullable = false, updatable = false)
    private BigDecimal newValue;

    @Column(name = "reason", nullable = false, updatable = false, length = 500)
    private String reason;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "changed_by", columnDefinition = "BINARY(16)", updatable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected SystemParameterChange() {
        // JPA
    }

    /** Tao 1 dong lich su moi - oldValue null nghia la gia tri khoi tao luc seed. */
    public static SystemParameterChange record(UUID id, String paramKey, BigDecimal oldValue, BigDecimal newValue,
            String reason, UUID changedBy, Instant now) {
        SystemParameterChange change = new SystemParameterChange();
        change.id = id;
        change.paramKey = paramKey;
        change.oldValue = oldValue;
        change.newValue = newValue;
        change.reason = reason;
        change.changedBy = changedBy;
        change.changedAt = now;
        return change;
    }

    public UUID getId() {
        return id;
    }

    public String getParamKey() {
        return paramKey;
    }

    public BigDecimal getOldValue() {
        return oldValue;
    }

    public BigDecimal getNewValue() {
        return newValue;
    }

    public String getReason() {
        return reason;
    }

    public UUID getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
