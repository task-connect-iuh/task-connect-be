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
    /** Tasker dong y tiep tuc ung tuyen sau khi Poster doi gio (TaskApplicationService.reconfirmAfterTimeChange()). */
    TIME_RECONFIRMED,
    /** 1 de xuat gia vua duoc ben con lai Dong y (TaskPriceNegotiationService.acceptPriceProposal()). */
    PRICE_PROPOSAL_ACCEPTED
}
