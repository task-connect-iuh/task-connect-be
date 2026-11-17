package vn.taskconnect.chat.dto.response;

import java.util.UUID;

/**
 * Tin hieu nhe bao FE co thay doi lien quan toi 1 application, publish qua WebSocket toi
 * "/user/{accountId}/queue/inbox" - FE nhan duoc thi goi lai GET /api/v1/chat/inbox de lam
 * moi danh sach/badge, khong nhet san du lieu day du de tranh trung lap logic loc tab o server.
 *
 * <p>{@code refreshMessages} = true khi tin moi la SYSTEM message dinh huong rieng cho tai khoan nhan
 * ping (khong phat len topic chung de khong lo cho ben kia): FE neu dang mo dung kenh nay thi tai lai
 * danh sach tin nhan. Cac ping thuong de false.
 */
public record InboxPingEvent(UUID applicationId, boolean refreshMessages) {

    public InboxPingEvent(UUID applicationId) {
        this(applicationId, false);
    }
}
