package vn.taskconnect.chat.api;

/**
 * Loai tin bao hieu cuoc goi thoai trong app (WebRTC, 2026-11-16). Client gui INVITE/ACCEPT/REJECT/CANCEL/END/OFFER/ANSWER/
 * CANDIDATE qua REST; server chuyen tiep cho ben con lai qua "/user/queue/call". BUSY/UNAVAILABLE/MISSED do SERVER tu phat
 * (khong client nao gui duoc): BUSY = ben kia dang trong cuoc goi khac, UNAVAILABLE = ben kia khong mo app luc goi, MISSED =
 * het thoi gian do chuong ma khong ai nghe. RINGING (2026-11-16) do MAY NGUOI NHAN gui khi app dang o tien canh va da hien man
 * cuoc goi den - server chuyen cho nguoi goi de doi "Dang ket noi" sang "Dang do chuong"; khong co RINGING trong
 * call_ring_ack_timeout_seconds thi nguoi goi nhan UNAVAILABLE (app o nen/khong mo).
 */
public enum CallSignalType {
    INVITE,
    RINGING,
    ACCEPT,
    REJECT,
    CANCEL,
    END,
    OFFER,
    ANSWER,
    CANDIDATE,
    BUSY,
    UNAVAILABLE,
    MISSED
}
