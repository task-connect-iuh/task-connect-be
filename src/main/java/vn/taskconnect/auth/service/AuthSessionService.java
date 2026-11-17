package vn.taskconnect.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.auth.dto.response.AuthSessionResponse;
import vn.taskconnect.auth.entity.AuthRefreshToken;
import vn.taskconnect.auth.entity.AuthRefreshToken.RevokedReason;
import vn.taskconnect.auth.repository.AuthRefreshTokenRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;

/**
 * "Thiet bi dang dang nhap" (V109, man Cai dat -> Tai khoan & bao mat): liet ke phien con hieu luc cua chinh minh,
 * dang xuat tu xa 1 thiet bi hoac moi thiet bi khac. Moi phien con hieu luc co dung 1 refresh token chua thu hoi
 * (token cu bi thu hoi moi lan xoay vong), nen "phien" = token song cua cung sessionId.
 *
 * <p>Hieu luc ngay: JwtAuthenticationFilter kiem tra phien cua access token con token song khong (AuthFacade.
 * isSessionActive), nen thiet bi bi dang xuat tu xa bi 401 o request ke tiep roi tu dang xuat, khong doi access token
 * het han. Ket noi WebSocket (STOMP) da mo tu truoc thi chi xac thuc 1 lan luc CONNECT nen khong bi cat.
 */
@Service
public class AuthSessionService {

    private final AuthRefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public AuthSessionService(AuthRefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    /** Phien con hieu luc, phien hien tai len dau roi theo lan hoat dong gan nhat. */
    @Transactional(readOnly = true)
    public List<AuthSessionResponse> listSessions(UUID accountId, UUID currentSessionId) {
        Instant now = clock.instant();
        return refreshTokenRepository.findByAccountIdAndRevokedAtIsNullAndExpiresAtAfter(accountId, now).stream()
                .map(token -> toResponse(token, currentSessionId))
                .sorted(Comparator.comparing(AuthSessionResponse::current).reversed()
                        .thenComparing(AuthSessionResponse::lastActiveAt, Comparator.reverseOrder()))
                .toList();
    }

    /** Dang xuat 1 thiet bi khac. Khong cho tu dang xuat chinh phien hien tai qua day (dung /auth/logout). */
    @Transactional
    public void revokeSession(UUID accountId, UUID sessionId, UUID currentSessionId) {
        if (sessionId.equals(currentSessionId)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Đây là thiết bị bạn đang dùng — hãy dùng nút Đăng xuất.");
        }
        List<AuthRefreshToken> tokens =
                refreshTokenRepository.findByAccountIdAndSessionIdAndRevokedAtIsNull(accountId, sessionId);
        if (tokens.isEmpty()) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        Instant now = clock.instant();
        tokens.forEach(token -> token.revoke(now, RevokedReason.REMOTE));
    }

    /** Dang xuat moi thiet bi tru phien hien tai. Tra ve so thiet bi vua dang xuat. */
    @Transactional
    public int revokeOtherSessions(UUID accountId, UUID currentSessionId) {
        Instant now = clock.instant();
        List<AuthRefreshToken> others = refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(accountId).stream()
                .filter(token -> !token.getSessionId().equals(currentSessionId))
                .toList();
        others.forEach(token -> token.revoke(now, RevokedReason.REMOTE));
        return (int) others.stream().map(AuthRefreshToken::getSessionId).distinct().count();
    }

    /** Anh xa 1 token song sang 1 dong thiet bi. */
    private AuthSessionResponse toResponse(AuthRefreshToken token, UUID currentSessionId) {
        String ua = token.getUserAgent();
        boolean mobileApp = "mobile".equals(token.getClientApp());
        String label = token.getDeviceName() != null && !token.getDeviceName().isBlank()
                ? token.getDeviceName()
                : describeUserAgent(ua, mobileApp);
        String type = mobileApp || isMobileUserAgent(ua) ? "MOBILE" : (ua != null ? "DESKTOP" : "UNKNOWN");
        return new AuthSessionResponse(token.getSessionId(), token.getClientApp(), label, type,
                token.getIpAddress(), token.getSessionStartedAt(), token.getCreatedAt(),
                token.getSessionId().equals(currentSessionId));
    }

    /** Nhan de doc tu User-Agent, vd "Chrome · Windows". Khong can chinh xac tuyet doi - chi de nguoi dung nhan ra. */
    static String describeUserAgent(String ua, boolean mobileApp) {
        if (ua == null || ua.isBlank()) {
            return mobileApp ? "Ứng dụng TaskConnect" : "Thiết bị không xác định";
        }
        String s = ua.toLowerCase(Locale.ROOT);
        String os;
        if (s.contains("windows")) {
            os = "Windows";
        } else if (s.contains("iphone") || s.contains("ipad") || s.contains("ios")) {
            os = "iOS";
        } else if (s.contains("android")) {
            os = "Android";
        } else if (s.contains("mac os") || s.contains("macintosh")) {
            os = "macOS";
        } else if (s.contains("linux")) {
            os = "Linux";
        } else {
            os = null;
        }
        if (mobileApp) {
            return os != null ? "Ứng dụng TaskConnect · " + os : "Ứng dụng TaskConnect";
        }
        String browser;
        if (s.contains("edg/")) {
            browser = "Edge";
        } else if (s.contains("opr/") || s.contains("opera")) {
            browser = "Opera";
        } else if (s.contains("coc_coc") || s.contains("coccoc")) {
            browser = "Cốc Cốc";
        } else if (s.contains("firefox/")) {
            browser = "Firefox";
        } else if (s.contains("chrome/") || s.contains("crios/")) {
            browser = "Chrome";
        } else if (s.contains("safari/")) {
            browser = "Safari";
        } else {
            browser = "Trình duyệt";
        }
        return os != null ? browser + " · " + os : browser;
    }

    /** User-Agent cua dien thoai/may tinh bang. */
    private static boolean isMobileUserAgent(String ua) {
        if (ua == null) {
            return false;
        }
        String s = ua.toLowerCase(Locale.ROOT);
        return s.contains("mobile") || s.contains("android") || s.contains("iphone") || s.contains("ipad");
    }
}
