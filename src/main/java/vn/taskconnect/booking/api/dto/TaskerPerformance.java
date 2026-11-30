package vn.taskconnect.booking.api.dto;

/**
 * Chi so hieu suat cua 1 Tasker cho ho so cong khai (yeu cau nguoi dung 2026-11-10).
 *
 * @param completedCount        so viec da hoan tat = Poster da xac nhan hoan tat (booking COMPLETED)
 * @param completionRatePercent % hoan thanh THANH CONG = (completedCount - so khieu nai tung mo cho Tasker nay) /
 *                              completedCount, lam tron so nguyen; null khi chua co viec nao xong. Doi dinh nghia
 *                              2026-11-28 (quyet dinh nguoi dung) - truoc do la "% hoan tat" tinh tren completedCount/
 *                              completedCount nen luon = 100 (Tasker khong con duong nao tu huy 1 booking da CONFIRMED,
 *                              xem Javadoc BookingStatus), vo nghia lam chi so. Gia tri khieu nai lay qua ComplaintFacade.
 *                              countComplaintsAgainstTasker() o ReputationController (khong tinh o day, tranh circular
 *                              bean dependency Booking<->Complaint) - BookingFacadeImpl.getTaskerPerformance() CHI tra
 *                              gia tri tam (chua tru khieu nai), controller ghi de lai gia tri that.
 * @param onTimeRatePercent     % dung gio = so lan den dung gio hoac truoc gio hen / so lan co ghi nhan gio den,
 *                              lam tron so nguyen; null khi chua co du lieu (chi tinh tu booking tao sau V111)
 */
public record TaskerPerformance(long completedCount, Integer completionRatePercent, Integer onTimeRatePercent) {
}
