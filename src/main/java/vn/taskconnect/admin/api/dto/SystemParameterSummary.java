package vn.taskconnect.admin.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import vn.taskconnect.admin.api.SystemParameterValueType;

/**
 * 1 tham so he thong Admin chinh duoc qua man rieng, dung cho GET /api/v1/admin/system-parameters
 * (xem design_handoff_system_parameters/README.md muc 2.4).
 */
public record SystemParameterSummary(
        String key,
        SystemParameterValueType valueType,
        BigDecimal value,
        BigDecimal defaultValue,
        BigDecimal minValue,
        BigDecimal maxValue,
        long version,
        Instant updatedAt,
        String updatedByEmail
) {
}
