package vn.taskconnect.payment.entity;

/**
 * Ly do mot khoan tien that khong dua duoc vao so sach nghiep vu - xem V146. Ba gia tri nay la ba
 * duong roi khoi luong xu ly webhook binh thuong, KHONG phai ba muc do nghiem trong: ca ba deu la
 * tien that dang nam o tai khoan thu ho va deu can Admin doi soat.
 */
public enum UnmatchedPaymentReason {

    /** orderCode khong tra cuu ra hold/topup/phi nen tang/cong no hoan tien nao. */
    NO_DESTINATION,

    /** Tien ve muon cho hold da FAILED nhung PayOS khong gui kem tai khoan nguon de hoan. */
    NO_PAYER_ACCOUNT,

    /** Transaction webhook da biet tien ve nhung nem loi va roll back - xem V146. */
    APPLY_FAILED
}
