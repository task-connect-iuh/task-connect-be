package vn.taskconnect.chat.api;

/**
 * Trang thai xu ly 1 de xuat (PRICE_PROPOSAL hoac RESCHEDULE_PROPOSAL). Xem
 * TaskConnect_Chat_ImplementationSpec.md muc 3 - moi application toi da 1 de xuat o PROPOSED
 * tai 1 thoi diem, khong co co che tu dong thay the (supersede) de xuat cu.
 * WITHDRAWN tach rieng khoi REJECTED tu 2026-10-12 (yeu cau nguoi dung) - truoc do ca 2 truong
 * hop "bi doi phuong Tu choi" va "chinh nguoi tao Thu hoi" deu dung chung REJECTED, khien UI
 * khong the hien dung ai la nguoi thuc hien (xem ChatMessage.markProposalRejected() cu va
 * TaskPriceHistoryEntryResponse Javadoc). REJECTED tu gio chi con nghia "bi doi phuong tu choi".
 * EXPIRED them 2026-11-16: de xuat DOI LICH chua ai duyet tu het han (xem
 * ChatService.sweepExpiredRescheduleProposals()) - khong ai Tu choi/Thu hoi, he thong tu dong.
 */
public enum ProposalStatus {
    PROPOSED,
    ACCEPTED,
    REJECTED,
    WITHDRAWN,
    EXPIRED
}
