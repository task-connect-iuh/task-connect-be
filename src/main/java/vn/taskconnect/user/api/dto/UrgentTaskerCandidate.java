package vn.taskconnect.user.api.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import vn.taskconnect.user.api.AvailabilityMode;

/**
 * Mot Tasker da qua cac dieu kien "nang luc + cong tac" de nhan thong bao viec gap (2026-11-15): ho so ky nang VERIFIED dung
 * nhom dich vu, KYC VERIFIED, dang bat "Dang nhan viec moi" va "Nhan viec gap" - xem UserFacade.findUrgentTaskerCandidates().
 * Mang them vi tri, ban kinh va lich ranh de module Matching loc tiep theo khoang cach/lich ranh va chon toi da N nguoi
 * gan nhat (module User chi anh xa du lieu, khong ap logic chon nguoi cua module goi).
 *
 * @param accountId id tai khoan Tasker
 * @param locationLat vi do hoat dong, null neu chua khai bao toa do (khong kiem tra duoc khoang cach)
 * @param locationLng kinh do hoat dong, null neu chua khai bao toa do
 * @param preferredRadiusKm ban kinh lam viec uu tien (km), null = khong gioi han
 * @param availabilityMode che do lich lam viec Tasker tu khai: FLEXIBLE (luon ranh), CUSTOM (theo khung gio), null (chua khai)
 * @param availability cac khung gio ranh trong tuan (chi co nghia khi CUSTOM/chua khai che do)
 */
public record UrgentTaskerCandidate(
        UUID accountId,
        BigDecimal locationLat,
        BigDecimal locationLng,
        Integer preferredRadiusKm,
        AvailabilityMode availabilityMode,
        List<TaskerMatchCandidateSummary.AvailabilitySlot> availability
) {
}
