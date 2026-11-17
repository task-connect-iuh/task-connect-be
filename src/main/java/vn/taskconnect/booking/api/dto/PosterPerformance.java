package vn.taskconnect.booking.api.dto;

/**
 * Chi so cong khai cua 1 Poster cho ho so cong khai (yeu cau nguoi dung 2026-11-10).
 *
 * @param completedCount so viec da hoan tat khi lam Poster = booking COMPLETED (chinh Poster da xac nhan hoan tat)
 */
public record PosterPerformance(long completedCount) {
}
