package vn.taskconnect.admin.api;

/** Kieu du lieu nghiep vu cua 1 tham so he thong - quyet dinh buoc nhap hop le (xem SystemParameterKey). */
public enum SystemParameterValueType {
    /** Ty le thap phan 0..1 (vd platform_fee_rate), toi da 3 chu so thap phan. */
    RATE,
    /** So gio, phai la so nguyen. */
    HOURS,
    /** So ngay, phai la so nguyen. */
    DAYS
}
