package vn.taskconnect.chat.infrastructure;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cau hinh may chu ICE cho cuoc goi thoai trong app, doc tu {@code app.call.*} (application.yml, anh xa tu bien moi truong
 * APP_CALL_*). stunUrls luon co (mac dinh STUN cong cong cua Google); turnUrls/turnUsername/turnCredential de trong thi
 * KHONG co TURN - cuoc goi van chay tren wifi/da so mang di dong nhung se that bai o mang co NAT doi xung. TURN la dich vu
 * thue ngoai (xem docs/adr/ADR-006-in-app-voice-call.md), khong phai container cua he thong.
 */
@ConfigurationProperties(prefix = "app.call")
public record CallProperties(List<String> stunUrls, List<String> turnUrls, String turnUsername, String turnCredential) {

    /** Chuan hoa: stunUrls rong thi dung STUN cong cong mac dinh; loai bo phan tu rong trong cac danh sach url. */
    public CallProperties {
        stunUrls = stunUrls == null ? List.of() : stunUrls.stream().filter(u -> u != null && !u.isBlank()).toList();
        if (stunUrls.isEmpty()) {
            stunUrls = List.of("stun:stun.l.google.com:19302");
        }
        turnUrls = turnUrls == null ? List.of() : turnUrls.stream().filter(u -> u != null && !u.isBlank()).toList();
    }

    /** Co day du thong tin TURN de gui cho client khong (url + username + credential). */
    public boolean hasTurn() {
        return !turnUrls.isEmpty() && turnUsername != null && !turnUsername.isBlank()
                && turnCredential != null && !turnCredential.isBlank();
    }
}
