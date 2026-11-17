package vn.taskconnect.auth.dto.request;

import jakarta.validation.constraints.NotNull;

/** Bat/tat email canh bao khi dang nhap tu thiet bi la - khong can mat khau (khong phai bien doi dang nhap). */
public record UpdateLoginAlertRequest(@NotNull Boolean enabled) {
}
