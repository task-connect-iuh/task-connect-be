package vn.taskconnect.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Bat/tat xac thuc hai lop qua email - bat buoc kem mat khau hien tai de xac nhan chinh chu. */
public record UpdateTwoFactorRequest(
        @NotNull Boolean enabled,
        @NotBlank String currentPassword
) {
}
