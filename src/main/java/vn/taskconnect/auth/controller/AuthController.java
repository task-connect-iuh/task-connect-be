package vn.taskconnect.auth.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.taskconnect.auth.dto.request.ChangePasswordRequest;
import vn.taskconnect.auth.dto.request.CheckPhoneRequest;
import vn.taskconnect.auth.dto.request.ForgotPasswordRequest;
import vn.taskconnect.auth.dto.request.GoogleLoginRequest;
import vn.taskconnect.auth.dto.request.GrantAdminRoleRequest;
import vn.taskconnect.auth.dto.request.LoginRequest;
import vn.taskconnect.auth.dto.request.RefreshTokenRequest;
import vn.taskconnect.auth.dto.request.RegisterRequest;
import vn.taskconnect.auth.dto.request.RequestNewEmailRequest;
import vn.taskconnect.auth.dto.request.ResendVerificationRequest;
import vn.taskconnect.auth.dto.request.ResetPasswordRequest;
import vn.taskconnect.auth.dto.request.RevokeAdminRoleRequest;
import vn.taskconnect.auth.dto.request.UpdatePhoneRequest;
import vn.taskconnect.auth.dto.request.VerifyEmailChangeOtpRequest;
import vn.taskconnect.auth.dto.request.VerifyEmailRequest;
import vn.taskconnect.auth.dto.response.ForgotPasswordResponse;
import vn.taskconnect.auth.dto.response.MobileTokenResponse;
import vn.taskconnect.auth.dto.response.ResendVerificationResponse;
import vn.taskconnect.auth.dto.response.TokenResponse;
import vn.taskconnect.auth.service.AuthService;
import vn.taskconnect.common.response.ApiResponse;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;
import vn.taskconnect.security.jwt.JwtProperties;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    /**
     * Ten va pham vi cookie chua refresh token. Path gioi han dung nhom endpoint auth -
     * cookie khong tu dinh kem o cac request khac (task, booking...), giam dien lo theo
     * 16-api-contract.md.
     *
     * <p>Ten cookie phan biet theo header {@code X-App} ("admin" hoac "client", moi FE tu
     * gan vao moi request toi /auth/*) - {@code refresh_token_admin} va {@code
     * refresh_token_client}. Ca hai app deu goi chung mot backend o cung origin
     * (localhost luc dev, cung mot domain API luc production), nen neu dung chung MOT ten
     * cookie, dang nhap o app nay se ghi de refresh token cua app kia trong cung trinh
     * duyet - dang nhap admin roi dang nhap client (hoac nguoc lai) se lam phien con lai
     * bi "danh cap" cookie va bi coi la refresh-token-reuse, tu dong bi thu hoi toan bo
     * phien. Tach ten cookie theo app giai quyet dut diem, khong can subdomain rieng.
     * Header thieu hoac gia tri la la mac dinh ve "client".
     *
     * <p>App thu ba, {@code "mobile"} (task-connect-mobile, React Native/Expo): van duoc cap
     * cookie {@code refresh_token_mobile} nhu tren (vo hai, RN fetch khong dung duoc), NHUNG
     * con nhan them refreshToken ngay trong JSON body (xem {@link #toMobileAwareBody}) vi RN
     * khong co cookie jar ben vung qua lan tat/mo app nhu browser - xem OQ-14,
     * docs/OPEN-QUESTIONS.md. Day la ngoai le CO CHU DICH, pham vi gioi han dung app "mobile",
     * khong anh huong "admin"/"client".
     */
    private static final String REFRESH_COOKIE_PREFIX = "refresh_token_";
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";
    private static final String APP_HEADER = "X-App";
    private static final String DEFAULT_APP = "client";
    private static final String MOBILE_APP = "mobile";
    private static final Set<String> KNOWN_APPS = Set.of("admin", "client", MOBILE_APP);

    private final AuthService authService;
    private final JwtProperties jwtProperties;

    public AuthController(AuthService authService, JwtProperties jwtProperties) {
        this.authService = authService;
        this.jwtProperties = jwtProperties;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return ApiResponse.ok(null, "Đăng ký thành công. Vui lòng kiểm tra email để lấy mã xác minh.");
    }

    @PostMapping("/login")
    public ApiResponse<Object> login(@Valid @RequestBody LoginRequest request,
            @RequestHeader(name = APP_HEADER, required = false) String app, HttpServletResponse response) {
        TokenResponse tokens = authService.login(request);
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(app, tokens.refreshToken()).toString());
        return ApiResponse.ok(toMobileAwareBody(app, tokens));
    }

    /**
     * Dang nhap hoac dang ky bang Google. Neu email trung mot tai khoan mat khau da co san
     * va chua tung gan Google, KHONG cap token o day - AuthService nem
     * GOOGLE_LINK_CONFIRMATION_REQUIRED, FE phai hoi lai nguoi dung roi goi
     * /google/confirm-link de thuc su lien ket.
     */
    @PostMapping("/google")
    public ApiResponse<Object> loginWithGoogle(@Valid @RequestBody GoogleLoginRequest request,
            @RequestHeader(name = APP_HEADER, required = false) String app, HttpServletResponse response) {
        TokenResponse tokens = authService.loginWithGoogle(request);
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(app, tokens.refreshToken()).toString());
        return ApiResponse.ok(toMobileAwareBody(app, tokens));
    }

    /**
     * Xac nhan gan tai khoan Google vao tai khoan mat khau da co san, chi goi sau khi nguoi
     * dung dong y o man hoi lai (tra ve tu /google voi loi GOOGLE_LINK_CONFIRMATION_REQUIRED).
     */
    @PostMapping("/google/confirm-link")
    public ApiResponse<Object> confirmGoogleLink(@Valid @RequestBody GoogleLoginRequest request,
            @RequestHeader(name = APP_HEADER, required = false) String app, HttpServletResponse response) {
        TokenResponse tokens = authService.confirmGoogleLink(request);
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(app, tokens.refreshToken()).toString());
        return ApiResponse.ok(toMobileAwareBody(app, tokens));
    }

    @PostMapping("/refresh")
    public ApiResponse<Object> refresh(
            @RequestHeader(name = APP_HEADER, required = false) String app,
            @RequestBody(required = false) RefreshTokenRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = resolveRefreshToken(request, app, body);
        TokenResponse tokens = authService.refresh(refreshToken);
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(app, tokens.refreshToken()).toString());
        return ApiResponse.ok(toMobileAwareBody(app, tokens));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestHeader(name = APP_HEADER, required = false) String app,
            @RequestBody(required = false) RefreshTokenRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = resolveRefreshToken(request, app, body);
        authService.logout(refreshToken);
        response.addHeader(HttpHeaders.SET_COOKIE, clearRefreshCookie(app).toString());
        return ApiResponse.ok(null);
    }

    /** Header X-App thieu hoac gia tri la ("khong phai admin/client/mobile") deu coi nhu "client". */
    private String resolveApp(String app) {
        return (app != null && KNOWN_APPS.contains(app)) ? app : DEFAULT_APP;
    }

    /**
     * Admin/client: tra nguyen TokenResponse (refreshToken van @JsonIgnore nhu truoc, khong
     * doi gi). Mobile: anh xa sang MobileTokenResponse de lo refreshToken trong body - RN
     * khong co cookie jar ben vung de dung cookie vua duoc set o tren, xem OQ-14. Tra Object
     * (khong phai TokenResponse) de Jackson serialize dung theo RUNTIME type cua gia tri tra
     * ve, khong phai theo kieu khai bao.
     */
    private Object toMobileAwareBody(String app, TokenResponse tokens) {
        if (!MOBILE_APP.equals(resolveApp(app))) {
            return tokens;
        }
        return new MobileTokenResponse(tokens.accessToken(), tokens.refreshToken(), tokens.tokenType(),
                tokens.expiresInSeconds(), tokens.accountId(), tokens.status(), tokens.roles(),
                tokens.needsPhoneVerification());
    }

    /**
     * Uu tien cookie httpOnly (hanh vi cu, khong doi cho admin/client) - chi fallback sang
     * body khi KHONG co cookie, truong hop cua mobile (goi /auth/refresh hoac /auth/logout
     * bang token tu doc tu expo-secure-store, khong co cookie nao de gui kem). Voi admin/
     * client hien tai (khong gui body nay) hai dong nay cho ket qua giong het
     * readRefreshCookie(request, app) truoc day.
     */
    private String resolveRefreshToken(HttpServletRequest request, String app, RefreshTokenRequest body) {
        String fromCookie = readRefreshCookie(request, app);
        if (fromCookie != null) {
            return fromCookie;
        }
        return body != null ? body.refreshToken() : null;
    }

    private String cookieName(String app) {
        return REFRESH_COOKIE_PREFIX + resolveApp(app);
    }

    private String readRefreshCookie(HttpServletRequest request, String app) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String name = cookieName(app);
        for (Cookie cookie : cookies) {
            if (cookie.getName().equals(name)) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /**
     * Dung ResponseCookie thay vi Cookie servlet thuong vi can dat SameSite - lop
     * jakarta.servlet.http.Cookie khong ho tro thuoc tinh nay.
     */
    private ResponseCookie refreshCookie(String app, String rawToken) {
        return ResponseCookie.from(cookieName(app), rawToken)
                .httpOnly(true)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ofDays(jwtProperties.refreshTokenTtlDays()))
                .build();
    }

    private ResponseCookie clearRefreshCookie(String app) {
        return ResponseCookie.from(cookieName(app), "")
                .httpOnly(true)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Lax")
                .path(REFRESH_COOKIE_PATH)
                .maxAge(0)
                .build();
    }

    @PostMapping("/verify-email")
    public ApiResponse<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        authService.verifyEmail(request);
        return ApiResponse.ok(null, "Xác minh email thành công.");
    }

    @PostMapping("/resend-verification")
    public ApiResponse<ResendVerificationResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        ResendVerificationResponse response = authService.resendVerification(request);
        return ApiResponse.ok(response,
                "Nếu email của bạn đang chờ xác minh, mã xác minh mới đã được gửi. Mã có hiệu lực trong 5 phút.");
    }

    @PostMapping("/forgot-password")
    public ApiResponse<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        ForgotPasswordResponse response = authService.forgotPassword(request);
        return ApiResponse.ok(response,
                "Nếu email của bạn tồn tại trong hệ thống, mã đặt lại mật khẩu đã được gửi. "
                        + "Mã có hiệu lực trong 5 phút.");
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.ok(null, "Đặt lại mật khẩu thành công. Vui lòng đăng nhập lại.");
    }

    /**
     * Doi mat khau khi da dang nhap. Nam duoi /api/v1/auth (PUBLIC_ENDPOINTS o SecurityConfig
     * cho phep moi request toi day di qua tang filter chain), nhung @PreAuthorize van chan
     * dung request khong kem access token hop le - JwtAuthenticationFilter luon chay truoc,
     * doc Authorization header bat ke duong dan co nam trong PUBLIC_ENDPOINTS hay khong.
     * Thu hoi het refresh token (xem AuthService.changePassword) nen xoa luon cookie phien
     * hien tai, giong het cach logout() dang lam.
     */
    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request,
            @RequestHeader(name = APP_HEADER, required = false) String app, HttpServletResponse response) {
        authService.changePassword(principal.accountId(), request);
        response.addHeader(HttpHeaders.SET_COOKIE, clearRefreshCookie(app).toString());
        return ApiResponse.ok(null, "Đổi mật khẩu thành công. Vui lòng đăng nhập lại.");
    }

    /**
     * Doi so dien thoai cua chinh minh - request phai kem firebaseIdToken vua xac minh xong
     * o FE (Firebase Phone Auth), AuthService xac minh lai token nay qua Firebase Admin SDK
     * va doi chieu claim phone_number truoc khi cho luu, loi AUTH-409-PHONE_EXISTS neu da co
     * tai khoan khac dung so nay. Dung chung cho ca man xac minh sau lan dang nhap dau tien
     * lan doi/them so o trang Ho so. Khac change-password: khong thu hoi phien, khong can
     * dang nhap lai.
     */
    @PatchMapping("/me/phone")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> updatePhone(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody UpdatePhoneRequest request) {
        authService.updatePhone(principal.accountId(), request);
        return ApiResponse.ok(null, "Cập nhật số điện thoại thành công.");
    }

    /**
     * Kiem tra so dien thoai da ton tai chua TRUOC khi gui OTP Firebase (buoc 1 cua
     * PhoneVerificationFlow.tsx), tranh nguoi dung phai cho den buoc nhap OTP moi biet so da
     * bi dung. Rate-limit rieng (RateLimitFilter) vi day la endpoint co the bi loi dung de do
     * xem so dien thoai nao da duoc dang ky (enumeration).
     */
    @PostMapping("/me/phone/check")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> checkPhoneAvailable(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody CheckPhoneRequest request) {
        authService.checkPhoneAvailable(principal.accountId(), request);
        return ApiResponse.ok(null);
    }

    /**
     * Buoc 1 doi email: gui OTP toi email hien tai. FE goi khi vua mo modal "Doi email".
     */
    @PostMapping("/me/email-change/request")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> requestEmailChange(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        authService.requestEmailChange(principal.accountId());
        return ApiResponse.ok(null, "Đã gửi mã xác minh đến email hiện tại của bạn.");
    }

    /** Buoc 2 doi email: xac minh OTP da gui toi email hien tai. */
    @PostMapping("/me/email-change/verify-old")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> verifyOldEmailForChange(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody VerifyEmailChangeOtpRequest request) {
        authService.verifyOldEmailForChange(principal.accountId(), request);
        return ApiResponse.ok(null, "Xác minh email hiện tại thành công.");
    }

    /** Buoc 3 doi email: nhan email moi, gui OTP rieng toi dia chi do. */
    @PostMapping("/me/email-change/new-email")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> requestNewEmailForChange(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody RequestNewEmailRequest request) {
        authService.requestNewEmailForChange(principal.accountId(), request);
        return ApiResponse.ok(null, "Đã gửi mã xác minh đến email mới của bạn.");
    }

    /**
     * Buoc 4 (cuoi) doi email: xac minh OTP email moi - thanh cong thi doi email that su.
     * Khong thu hoi phien/cookie: access token hien tai van con hieu luc (accountId khong
     * doi), khac han change-password/resetPassword.
     */
    @PostMapping("/me/email-change/confirm")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> confirmEmailChange(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody VerifyEmailChangeOtpRequest request) {
        authService.confirmEmailChange(principal.accountId(), request);
        return ApiResponse.ok(null, "Đổi email thành công.");
    }

    /**
     * Chi super-admin: gan role ADMIN cho tai khoan co email trong request. Yeu cau
     * hasRole('ADMIN') o day chi loc bot request tu tai khoan khong phai admin nao ca -
     * kiem tra "co dung la super-admin hay khong" nam o AuthService.grantAdminRole(), vi
     * admin thuong cung mang ROLE_ADMIN nhung khong duoc phep goi endpoint nay.
     */
    @PostMapping("/admins/grant")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> grantAdminRole(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody GrantAdminRoleRequest request) {
        authService.grantAdminRole(principal.accountId(), request);
        return ApiResponse.ok(null, "Đã gán quyền quản trị.");
    }

    /** Chi super-admin: thu hoi role ADMIN cua tai khoan co email trong request. */
    @PostMapping("/admins/revoke")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> revokeAdminRole(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody RevokeAdminRoleRequest request) {
        authService.revokeAdminRole(principal.accountId(), request);
        return ApiResponse.ok(null, "Đã thu hồi quyền quản trị.");
    }
}
