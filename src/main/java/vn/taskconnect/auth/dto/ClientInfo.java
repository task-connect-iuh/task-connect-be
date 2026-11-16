package vn.taskconnect.auth.dto;

/**
 * Thong tin thiet bi cua request cap token (dang nhap/refresh/xac minh 2 lop) - AuthController doc tu header,
 * AuthService ghi vao auth_refresh_tokens de man "Thiet bi dang dang nhap" hien thi (V109).
 *
 * @param app        client | admin | mobile (header X-App da chuan hoa)
 * @param deviceName ten thiet bi app mobile tu gui (header X-Device-Name), null voi trinh duyet
 * @param userAgent  header User-Agent, da cat ngan
 * @param ipAddress  IP nguoi goi (uu tien X-Forwarded-For khi chay sau proxy)
 */
public record ClientInfo(String app, String deviceName, String userAgent, String ipAddress) {

    /** Khong ro thiet bi - dung cho test va cac duong goi noi bo. */
    public static final ClientInfo UNKNOWN = new ClientInfo(null, null, null, null);
}
