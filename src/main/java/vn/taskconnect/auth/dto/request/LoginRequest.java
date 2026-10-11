package vn.taskconnect.auth.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * @param email    Dinh danh dang nhap - email HOAC so dien thoai dang dia phuong (0xxxxxxxxx).
 *                 Khong con @Email: AuthService.login() tu nhan dien dang nao (xem
 *                 looksLikePhone()) roi tim theo email hoac phone tuong ung, mot dinh dang
 *                 khong khop ca hai don gian khong tim thay tai khoan nao (AUTH-401-INVALID_CREDENTIALS),
 *                 khong can validate rieng de tranh them kenh lo thong tin.
 * @param password Mat khau dang plaintext tu client, so sanh BCrypt trong AuthService.login().
 */
public record LoginRequest(
        @NotBlank String email,
        @NotBlank String password
) {
}
