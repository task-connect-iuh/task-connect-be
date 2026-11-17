package vn.taskconnect.auth.dto.response;

import java.time.Instant;

/**
 * Trang thai bao mat cua tai khoan dang dang nhap - man Cai dat -> Tai khoan & bao mat.
 *
 * @param email            email dang nhap
 * @param phone            so dien thoai (null neu chua co)
 * @param phoneVerified    so dien thoai da xac minh qua Firebase chua
 * @param hasPassword      tai khoan co mat khau khong (tai khoan tao bang Google co the chua co)
 * @param googleLinked     da lien ket dang nhap Google chua
 * @param twoFactorEnabled dang bat xac thuc hai lop qua email
 * @param loginAlertEnabled dang bat email canh bao khi dang nhap tu thiet bi la
 * @param createdAt        ngay tao tai khoan
 */
public record SecuritySettingsResponse(
        String email,
        String phone,
        boolean phoneVerified,
        boolean hasPassword,
        boolean googleLinked,
        boolean twoFactorEnabled,
        boolean loginAlertEnabled,
        Instant createdAt
) {
}
