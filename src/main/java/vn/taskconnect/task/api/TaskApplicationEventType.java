package vn.taskconnect.task.api;

/**
 * Loai 1 moc dang chu y trong vong doi don ung tuyen (yeu cau nguoi dung 2026-10-06, banner
 * thong bao tren the ung vien o trang "Chi tiet cong viec" Poster). Xem
 * V56__create_task_application_events_table.sql va TaskApplicationEvent.java.
 */
public enum TaskApplicationEventType {
    /** Tasker tu ung tuyen (TaskApplicationService.apply(), KHONG tinh hoi them/duoc moi). */
    CREATED,
    /** Tasker tu rut don (TaskApplicationService.withdraw()). */
    WITHDRAWN,
    /**
     * Tasker bam "Van nhan viec" khi don dang TIME_CHANGED_NEEDS_RECONFIRM (TaskApplicationService.
     * reconfirmAfterTimeChange()) - xoa MOI ly do cho xac nhan (gio lan gia), ten giu nguyen de khong doi du lieu cu.
     */
    TIME_RECONFIRMED,
    /** 1 de xuat gia vua duoc ben con lai Dong y (TaskPriceNegotiationService.acceptPriceProposal()). */
    PRICE_PROPOSAL_ACCEPTED,
    /**
     * Poster tu choi de xuat gia cua Tasker trong luc don PENDING (TaskPriceNegotiationService.
     * markPriceProposalRejected()) - don chuyen TIME_CHANGED_NEEDS_RECONFIRM, danh dau ly do "gia" (2026-11-06).
     */
    PRICE_PROPOSAL_REJECTED
}
