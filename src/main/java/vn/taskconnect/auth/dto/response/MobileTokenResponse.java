package vn.taskconnect.auth.dto.response;

import java.util.Set;
import java.util.UUID;
import vn.taskconnect.auth.api.AccountRole;
import vn.taskconnect.auth.api.AccountStatus;

/**
 * Giong het TokenResponse nhung KHONG @JsonIgnore refreshToken - chi dung cho nhanh
 * mobile (X-App: mobile) o AuthController.toMobileAwareBody(). Tach DTO rieng (khong
 * bo @JsonIgnore tren TokenResponse) de khong co duong nao lam lo refreshToken cho
 * admin/client, du co sai sot code sau nay o nhanh khac. Xem OQ-14, docs/OPEN-QUESTIONS.md.
 */
public record MobileTokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInSeconds,
        UUID accountId,
        AccountStatus status,
        Set<AccountRole> roles,
        boolean needsPhoneVerification
) {
}
