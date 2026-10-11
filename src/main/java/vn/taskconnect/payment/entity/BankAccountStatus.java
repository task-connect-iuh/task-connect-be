package vn.taskconnect.payment.entity;

/**
 * Trang thai 1 tai khoan ngan hang Tasker lien ket de rut tien (payment_bank_accounts) - chi
 * tiet trien khai noi bo cua PaymentBankAccount, khong public. PENDING_VERIFICATION luc moi tao,
 * chuyen VERIFIED sau khi ten chu tai khoan PayOS tra ve khop fullNameOnId da KYC (qua
 * UserFacade, chua noi logic nay o dot nay - xem V66, docs/PROGRESS-PAYMENT-MODULE.md).
 */
enum BankAccountStatus {
    PENDING_VERIFICATION,
    VERIFIED,
    REJECTED
}
