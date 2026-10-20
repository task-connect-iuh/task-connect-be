package vn.taskconnect.payment.api;

/**
 * Trang thai 1 tai khoan ngan hang Tasker lien ket de rut tien (payment_bank_accounts, xem V66).
 * Public (khac thiet ke ban dau "khong public" cua V66) vi BankAccountSummary - DTO tra ra
 * ngoai module qua PaymentFacade - can khai bao kieu nay, cung tien le voi EscrowHoldStatus.
 * VERIFIED/REJECTED quyet dinh NGAY luc lien ket (so sanh ten nhap voi fullNameOnId da KYC
 * VERIFIED qua UserFacade.findVerifiedIdentity(), xem PaymentFacadeImpl.linkBankAccount()) -
 * KHONG co buoc cho Admin duyet thu cong, PENDING_VERIFICATION thuc te chi ton tai trong khoanh
 * khac ngan giua luc tao doi tuong va luc goi verify()/reject() trong CUNG 1 transaction.
 */
public enum BankAccountStatus {
    PENDING_VERIFICATION,
    VERIFIED,
    REJECTED
}
