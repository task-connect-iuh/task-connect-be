package vn.taskconnect.task.dto.request;

import vn.taskconnect.task.api.ExtraCostWithdrawReason;

/**
 * Yeu cau Tasker thu hoi 1 batch chi phi phat sinh - dung cho
 * POST .../extra-costs/{batchId}/withdraw (yeu cau nguoi dung 2026-10-29). reasonCode tuy chon
 * khi batch dang PENDING (giu hanh vi cu), nhung BAT BUOC khi batch dang APPROVED (gia thuc te
 * lech khoang da duyet) - validate o TaskExtraCostService.withdraw(). reasonNote bat buoc khi
 * reasonCode = OTHER.
 */
public record WithdrawExtraCostBatchRequest(ExtraCostWithdrawReason reasonCode, String reasonNote) {
}
