package vn.taskconnect.common.time;

import java.time.ZoneId;

/**
 * Mui gio nghiep vu duy nhat cua he thong - gio Viet Nam (UTC+7). Moi moc gio nguoi dung nhin thay
 * hoac nghiep vu tinh theo "ngay/gio" (gio hen co mat, nhac lich 20:00 hom truoc, khop lich ranh
 * Tasker, dinh dang gio trong tin SYSTEM...) deu quy doi qua hang so nay.
 *
 * <p>KHONG thay doi quy uoc LUU TRU: DB va {@code Clock} van luon UTC (xem TimeConfig va
 * docs/DECISIONS-LOG.md muc 15-18 - da thu luu UTC+7 o tang DB va revert). Chi dung hang so nay o
 * buoc tinh toan/hien thi, khong dua vao mui gio mac dinh cua JVM/container (co the dang la UTC).
 * Gom ve 1 cho 2026-11-04 (truoc do ChatSystemMessages va TaskerMatchingService tu khai bao rieng).
 */
public final class AppTimeZone {

    /** Gio Viet Nam - san pham chi phuc vu thi truong trong nuoc, khong co nhu cau da mui gio. */
    public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private AppTimeZone() {
        // Chi chua hang so, khong tao instance.
    }
}
