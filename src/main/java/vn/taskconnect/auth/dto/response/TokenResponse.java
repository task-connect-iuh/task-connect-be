package vn.taskconnect.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Set;
import java.util.UUID;
import vn.taskconnect.auth.api.AccountRole;
import vn.taskconnect.auth.api.AccountStatus;

/**
 * @param status                  trang thai tai khoan hien tai. Voi login(), gia tri thuc te luon la
 *                                 ACTIVE (UNVERIFIED/LOCKED/SUSPENDED da bi chan truoc khi cap token).
 *                                 Voi refresh(), truong nay chi phan anh lai status hien co trong DB,
 *                                 khong tu chan token moi neu tai khoan bi SUSPENDED sau khi phien da
 *                                 mo - refresh() chua kiem tra lai status (ngoai pham vi thay doi nay).
 * @param refreshToken             khong bao gio serialize ra client ({@code @JsonIgnore}) - theo
 *                                 16-api-contract.md, refresh token chi duoc truyen qua cookie
 *                                 {@code httpOnly}. AuthController van doc duoc gia tri nay tu object
 *                                 Java de dung Set-Cookie, chi khong lo ra JSON body.
 * @param needsPhoneVerification   true khi tai khoan NAY CHUA xac minh so dien thoai
 *                                 (account.getPhoneVerifiedAt() == null, xem AuthService.issueTokens()) -
 *                                 tinh toan lai TU DAU tren MOI lan cap token (login, Google,
 *                                 refresh), khong con la tin hieu mot-lan-duy-nhat kieu "lan
 *                                 dang nhap dau tien" nhu firstLogin truoc day. FE dung co nay
 *                                 o ca GuestGuard (ngay sau dang nhap) va RoleGuard (moi trang
 *                                 trong luc da dang nhap) de bat buoc xac minh truoc khi cho
 *                                 vao he thong - khong con nut "Bo qua".
 */
public record TokenResponse(
        String accessToken,
        @JsonIgnore String refreshToken,
        String tokenType,
        long expiresInSeconds,
        UUID accountId,
        AccountStatus status,
        Set<AccountRole> roles,
        boolean needsPhoneVerification
) {
}
