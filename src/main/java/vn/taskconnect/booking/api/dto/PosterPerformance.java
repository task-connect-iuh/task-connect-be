package vn.taskconnect.booking.api.dto;

/**
 * Chi so cong khai cua 1 Poster cho ho so cong khai (yeu cau nguoi dung 2026-11-10; mo rong
 * 2026-11-28 them bookedCount/onTimePayoutRatePercent/avgPayoutHours/openComplaintsCount cho the
 * "UY TIN CHI TRA").
 *
 * @param completedCount           so viec da hoan tat khi lam Poster = booking COMPLETED (chinh Poster da xac nhan hoan tat)
 * @param bookedCount               "Viec da dat" = tong so booking cua Poster TRU CANCELLED (cach tinh de trien khai
 *                                  nhat da chot voi nguoi dung 2026-11-28; gom ca booking dang chay/da COMPLETED, chi
 *                                  tru cac lan dat roi khong thanh - xem BookingRepository.countByPosterIdAndStatusNot())
 * @param onTimePayoutRatePercent  "Giai ngan dung han" = % booking COMPLETED ma CHINH Poster tu bam xac nhan (khong
 *                                 tinh booking he thong tu dong xac nhan thay sau booking_auto_confirm_window_hours
 *                                 gio, V150) tren tong so booking COMPLETED, lam tron so nguyen; null khi Poster chua
 *                                 co booking COMPLETED nao (UI hien "—")
 * @param avgPayoutHours          "Thoi gian giai ngan trung binh" = trung binh so gio tu luc Tasker bao xong
 *                                 (awaitingConfirmationAt) den luc COMPLETED (completedAt), lam tron so nguyen, chi
 *                                 tinh tren booking co du 2 moc thoi gian nay (tu V150 tro di); null khi chua co du
 *                                 lieu
 * @param openComplaintsCount     "Khieu nai mo" = so khieu nai cua Poster dang NEGOTIATING hoac ARBITRATION (chua co
 *                                 ket luan cuoi) - tinh o ReputationController (goi ComplaintFacade), BookingFacadeImpl
 *                                 tra ve 0 mac dinh de tranh circular bean dependency giua Booking va Complaint
 */
public record PosterPerformance(long completedCount, long bookedCount, Integer onTimePayoutRatePercent,
        Integer avgPayoutHours, long openComplaintsCount) {
}
