package vn.taskconnect.user.api.dto;

import java.util.UUID;

/**
 * Ten hop phap theo CCCD cua 1 tai khoan DA co KYC o trang thai VERIFIED (khong phai lan nop
 * gan nhat bat ke trang thai) - dung boi module Payment de xac thuc ten chu tai khoan ngan hang
 * luc Tasker lien ket tai khoan rut tien, xem UserFacade.findVerifiedIdentity().
 */
public record VerifiedIdentitySummary(
        UUID accountId,
        String fullNameOnId
) {
}
