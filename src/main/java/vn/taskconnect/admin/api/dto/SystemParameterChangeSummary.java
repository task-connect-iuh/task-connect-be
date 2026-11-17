package vn.taskconnect.admin.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** 1 dong lich su thay doi cua 1 tham so he thong, moi nhat truoc (xem SystemParameterSummary). */
public record SystemParameterChangeSummary(
        UUID id,
        BigDecimal oldValue,
        BigDecimal newValue,
        String reason,
        String changedByEmail,
        Instant changedAt
) {
}
