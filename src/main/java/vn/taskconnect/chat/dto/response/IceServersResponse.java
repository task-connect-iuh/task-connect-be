package vn.taskconnect.chat.dto.response;

import java.util.List;

/** Danh sach may chu ICE (STUN/TURN) client dung de dung RTCPeerConnection - GET .../call/ice-servers. */
public record IceServersResponse(List<IceServer> iceServers) {

    /** 1 may chu ICE: STUN chi co urls, TURN co them username/credential (null voi STUN). */
    public record IceServer(List<String> urls, String username, String credential) {
    }
}
