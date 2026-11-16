package vn.taskconnect.auth.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * 1 thiet bi/phien dang dang nhap - man "Thiet bi dang dang nhap".
 *
 * @param sessionId    dinh danh phien (on dinh qua cac lan xoay vong refresh token)
 * @param app          client (web) | admin | mobile, null voi phien tao truoc V109
 * @param deviceLabel  nhan de doc, vd "Chrome · Windows" hoac ten may mobile tu gui
 * @param deviceType   DESKTOP | MOBILE | UNKNOWN - FE chon icon
 * @param ipAddress    IP lan cap token gan nhat
 * @param startedAt    thoi diem dang nhap
 * @param lastActiveAt lan cuoi phien duoc lam moi token (xap xi lan hoat dong gan nhat)
 * @param current      true neu la chinh phien dang goi API
 */
public record AuthSessionResponse(
        UUID sessionId,
        String app,
        String deviceLabel,
        String deviceType,
        String ipAddress,
        Instant startedAt,
        Instant lastActiveAt,
        boolean current
) {
}
