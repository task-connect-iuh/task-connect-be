package vn.taskconnect.task.dto.request;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Yeu cau Tasker gui vi tri hien tai (2026-10-07) - dung cung do chinh xac voi Task.lat/lng. */
public record UpdateBookingLocationRequest(@NotNull BigDecimal lat, @NotNull BigDecimal lng) {
}
