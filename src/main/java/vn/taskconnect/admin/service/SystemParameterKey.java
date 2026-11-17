package vn.taskconnect.admin.service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;
import vn.taskconnect.admin.api.SystemParameterValueType;

/**
 * Gioi han cung (hard limit) cua 6 tham so he thong Admin chinh duoc - hang trong code, KHONG
 * doc tu DB, de Admin khong the tu nang gioi han bang cach sua truc tiep cot min_value/max_value
 * (xem design_handoff_system_parameters/README.md muc 1 va 2.1). Cot min/max trong bang
 * system_parameters chi de FE hien thi, gia tri thuc te dung validate luon lay tu day.
 */
enum SystemParameterKey {

    PLATFORM_FEE_RATE("platform_fee_rate", SystemParameterValueType.RATE,
            new BigDecimal("0.01"), new BigDecimal("0.15"), 3),
    COMPLAINT_WINDOW_HOURS("complaint_window_hours", SystemParameterValueType.HOURS,
            BigDecimal.valueOf(24), BigDecimal.valueOf(336), 0),
    COMPLAINT_NEGOTIATION_HOURS("complaint_negotiation_hours", SystemParameterValueType.HOURS,
            BigDecimal.valueOf(12), BigDecimal.valueOf(120), 0),
    REFUND_OBLIGATION_PAYMENT_DEADLINE_DAYS("refund_obligation_payment_deadline_days", SystemParameterValueType.DAYS,
            BigDecimal.valueOf(1), BigDecimal.valueOf(14), 0),
    BOOKING_CANCELLATION_WINDOW_HOURS("booking_cancellation_window_hours", SystemParameterValueType.HOURS,
            BigDecimal.valueOf(1), BigDecimal.valueOf(72), 0),
    REWORK_DEADLINE_DEFAULT_DAYS("rework_deadline_default_days", SystemParameterValueType.DAYS,
            BigDecimal.valueOf(1), BigDecimal.valueOf(14), 0);

    private final String key;
    private final SystemParameterValueType valueType;
    private final BigDecimal minValue;
    private final BigDecimal maxValue;
    private final int maxScale;

    SystemParameterKey(String key, SystemParameterValueType valueType, BigDecimal minValue, BigDecimal maxValue,
            int maxScale) {
        this.key = key;
        this.valueType = valueType;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.maxScale = maxScale;
    }

    static Optional<SystemParameterKey> fromKey(String key) {
        return Arrays.stream(values()).filter(k -> k.key.equals(key)).findFirst();
    }

    String key() {
        return key;
    }

    SystemParameterValueType valueType() {
        return valueType;
    }

    BigDecimal minValue() {
        return minValue;
    }

    BigDecimal maxValue() {
        return maxValue;
    }

    /** So chu so thap phan toi da cho phep (0 = phai la so nguyen, nhu HOURS/DAYS). */
    int maxScale() {
        return maxScale;
    }
}
