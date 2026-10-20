package vn.taskconnect.payment.service;

import java.time.Duration;

/**
 * Lich retry tu dong khi goi PayOS payout loi (Checkpoint 9, quyet dinh nguoi dung cu the) - 6
 * lan thu: lan 1 ngay lap tuc, roi cho them 1/5/15/30/60 phut truoc moi lan thu tiep theo. Het
 * 6 lan van loi thi coi la FAILED han (xem PaymentWithdrawRequest.markFailed()) - Tasker phai
 * chu dong kich hoat lai qua PaymentFacade.retryFailedPayout(). Dung chung giua
 * PaymentFacadeImpl (lan thu dau tien, dong bo ngay sau release()) va PaymentPayoutRetryJob
 * (cac lan thu lai sau, chay dinh ky) - dat o day thay vi lap lai hang so o ca 2 noi de tranh
 * lech so lieu neu sua sau nay.
 */
final class PayoutRetryPolicy {

    /** Tong so lan thu toi da (ke ca lan dau), truoc khi coi la FAILED han. */
    static final int MAX_ATTEMPTS = 6;

    // Khoang cho SAU KHI lan thu thu i (1-based, i = 1..5) that bai, truoc khi thu lan i+1.
    private static final Duration[] DELAY_AFTER_ATTEMPT = {
            Duration.ofMinutes(1),
            Duration.ofMinutes(5),
            Duration.ofMinutes(15),
            Duration.ofMinutes(30),
            Duration.ofMinutes(60),
    };

    private PayoutRetryPolicy() {
        // Chi chua hang so/ham tinh, khong khoi tao duoc.
    }

    /** Lan thu so attemptNumber (1-based) vua that bai - con can thu lai nua khong. */
    static boolean isExhausted(int attemptNumber) {
        return attemptNumber >= MAX_ATTEMPTS;
    }

    /** Khoang cho truoc lan thu tiep theo, ngay sau khi lan thu so attemptNumber (1-based, tu 1 den 5) vua that bai. */
    static Duration delayAfter(int attemptNumber) {
        return DELAY_AFTER_ATTEMPT[attemptNumber - 1];
    }
}
