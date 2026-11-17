package vn.taskconnect.security.jwt;

import java.util.Set;
import java.util.UUID;

/**
 * Principal dat vao SecurityContext sau khi JwtAuthenticationFilter xac thuc thanh cong.
 * Chi mang accountId va ten vai tro (String) - khong phu thuoc kieu du lieu noi bo cua
 * module Auth, giu security/ tach biet khoi tung module nghiep vu.
 *
 * <p>sessionId (claim "sid", V109): phien dang nhap da cap access token nay - dung de danh dau "Thiet bi nay" o man
 * Thiet bi dang dang nhap. Null voi access token phat truoc khi co claim nay.
 */
public record AuthenticatedPrincipal(UUID accountId, Set<String> roles, UUID sessionId) {

    /** Principal khong kem phien (access token cu) - giu tuong thich cac cho tao principal 2 tham so. */
    public AuthenticatedPrincipal(UUID accountId, Set<String> roles) {
        this(accountId, roles, null);
    }
}
