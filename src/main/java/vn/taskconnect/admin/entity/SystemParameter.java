package vn.taskconnect.admin.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.admin.api.SystemParameterValueType;

/**
 * 1 nguong nghiep vu Admin chinh duoc qua man rieng - co min/max/default/version/lich su
 * (xem design_handoff_system_parameters/README.md). Khac admin_system_parameters (key-value
 * don gian, chi doc): bang nay ho tro optimistic lock thu cong qua {@code version} va ghi
 * SystemParameterChange moi lan sua.
 */
@Entity
@Table(name = "system_parameters")
public class SystemParameter {

    @Id
    @Column(name = "param_key", nullable = false, updatable = false, length = 64)
    private String paramKey;

    @Column(name = "value_decimal", nullable = false)
    private BigDecimal value;

    @Column(name = "default_value", nullable = false, updatable = false)
    private BigDecimal defaultValue;

    @Column(name = "min_value", nullable = false, updatable = false)
    private BigDecimal minValue;

    @Column(name = "max_value", nullable = false, updatable = false)
    private BigDecimal maxValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "value_type", nullable = false, updatable = false, length = 16)
    private SystemParameterValueType valueType;

    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "updated_by", columnDefinition = "BINARY(16)")
    private UUID updatedBy;

    protected SystemParameter() {
        // JPA
    }

    /**
     * Ap gia tri moi - goi sau khi service da kiem tra {@code expectedVersion} khop
     * {@link #version} hien tai (xem AdminFacadeImpl.updateSystemParameter()). Tu tang version.
     */
    public void applyNewValue(BigDecimal newValue, UUID updatedBy, Instant now) {
        this.value = newValue;
        this.updatedBy = updatedBy;
        this.updatedAt = now;
        this.version += 1;
    }

    public String getParamKey() {
        return paramKey;
    }

    public BigDecimal getValue() {
        return value;
    }

    public BigDecimal getDefaultValue() {
        return defaultValue;
    }

    public BigDecimal getMinValue() {
        return minValue;
    }

    public BigDecimal getMaxValue() {
        return maxValue;
    }

    public SystemParameterValueType getValueType() {
        return valueType;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }
}
