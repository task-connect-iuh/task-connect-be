package vn.taskconnect.task.dto.response;

import java.time.Instant;

/**
 * Tom tat anh huong cua lan Poster doi "Thoi gian mong muon" gan nhat con hieu luc (UC07 Tier 3) -
 * hien o header khoi "Ung vien" trang "Chi tiet cong viec" (yeu cau nguoi dung 2026-10-06). CHI
 * tra ve (khac null) khi waitingCount > 0 - theo dung yeu cau "chi hien sau khi da co pending,
 * neu chua co thi chua can hien thi" (xem TaskService.resolveTimeChangeSummary). reconfirmedCount/
 * withdrawnCount dem tu task_application_events co refTaskEditEventId trung voi lan doi gio nay.
 */
public record TimeChangeSummaryResponse(
        Instant changedAt,
        Instant fromScheduledAt,
        Instant toScheduledAt,
        int waitingCount,
        int reconfirmedCount,
        int withdrawnCount
) {
}
