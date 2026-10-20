package vn.taskconnect.payment.api.dto;

/**
 * Tong hop so du/tam giu cho trang Overview (chu dong yeu cau nguoi dung 2026-10-20) - mot endpoint
 * tra ve ca 4 chi so cung luc (held as poster, released as poster, held as tasker, completed payouts)
 * de FE chi goi 1 lan thay vi 4 endpoint rieng. DTO dung chung cho ca Poster va Tasker - vai tro
 * nao thi chi lay truong lien quan (Poster bo qua completedPayouts/heldAsTasker, Tasker bo qua
 * heldAsPoster/releasedAsPoster).
 */
public record OverviewSummary(
        /** Tong held_amount dang giu (HELD) cua tat ca booking accountId nay la POSTER - dung cho the "Tien dang tam giu" cua Poster. */
        long heldAsPoster,

        /** Tong held_amount da giai ngan (RELEASED) cua tat ca booking accountId nay la POSTER - dung cho the "Da giai ngan" cua Poster. */
        long releasedAsPoster,

        /** Tong held_amount dang giu (HELD) cua tat ca booking accountId nay la TASKER - dung cho the "Dang tam giu cho ban" cua Tasker. */
        long heldAsTasker,

        /**
         * Tong tien da duoc chi tra thanh cong (COMPLETED) cho tasker nay - dung cho the "Tong thu
         * nhap" cua Tasker. Tinh tu payment_withdraw_requests.amount voi status = COMPLETED (tien
         * da duoc chuyen ve ngan hang that su, khong con trong vi). KHONG dung walletBalance nua vi
         * khi payout COMPLETED thi tien da bi tru khoi vi roi (balance = 0).
         */
        long completedPayouts
) {
}
