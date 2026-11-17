package vn.taskconnect.matching.service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;
import vn.taskconnect.common.geo.GeoUtils;
import vn.taskconnect.common.time.AppTimeZone;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.user.api.AvailabilityMode;
import vn.taskconnect.user.api.dto.TaskerMatchCandidateSummary;
import vn.taskconnect.user.api.dto.UrgentTaskerCandidate;

/**
 * Chon toi da N Tasker nhan thong bao 1 viec gap (quyet dinh nguoi dung 2026-11-15) tu cac ung vien da qua dieu kien nang luc
 * + cong tac (UserFacade.findUrgentTaskerCandidates). Loc theo thu tu:
 * <ol>
 * <li>Bo chinh Poster (1 tai khoan co the mang ca 2 vai tro).</li>
 * <li>Phai co toa do (khong co thi khong kiem tra duoc khoang cach - cung quy tac TaskerMatchingService.rankCandidates) va nam
 * trong ban kinh lam viec uu tien cua Tasker (preferredRadiusKm null = khong gioi han).</li>
 * <li>Phai ranh luc hen: che do FLEXIBLE luon ranh; khai khung gio thi gio hen (gio Viet Nam) phai roi vao 1 khung dung thu;
 * chua khai ca che do lan khung gio thi KHONG co co so de loai nen van giu (Tasker da chu dong bat "Nhan viec gap").</li>
 * <li>Xep theo khoang cach tang dan, roi lay lan luot toi da {@code limit} nguoi khong bi trung gio voi viec da nhan khac
 * (Poster van bi chan khi chon Tasker trung gio nen bao ho cung vo ich).</li>
 * </ol>
 */
@Component
public class UrgentTaskerSelector {

    /**
     * Tra ve toi da {@code limit} accountId theo thu tu gan nhat truoc. hasScheduleConflict chi duoc goi voi nguoi da qua
     * 3 buoc loc dau va chi toi khi du {@code limit} nguoi (tranh truy van booking thua cho ca danh sach dai).
     */
    public List<UUID> select(TaskSummary task, List<UrgentTaskerCandidate> candidates, UUID posterId,
            Predicate<UUID> hasScheduleConflict, int limit) {
        if (limit <= 0 || task.lat() == null || task.lng() == null) {
            return List.of();
        }
        return candidates.stream()
                .filter(c -> !c.accountId().equals(posterId))
                .filter(c -> c.locationLat() != null && c.locationLng() != null)
                .map(c -> new Nearby(c, GeoUtils.distanceKm(task.lat(), task.lng(), c.locationLat(), c.locationLng())))
                .filter(n -> n.candidate().preferredRadiusKm() == null || n.distanceKm() <= n.candidate().preferredRadiusKm())
                .filter(n -> isFreeAt(task, n.candidate()))
                .sorted(Comparator.comparingDouble(Nearby::distanceKm))
                .map(n -> n.candidate().accountId())
                .filter(accountId -> !hasScheduleConflict.test(accountId))
                .limit(limit)
                .toList();
    }

    /** Ung vien kem khoang cach toi viec (km) - chi dung noi bo de loc theo ban kinh va sap xep. */
    private record Nearby(UrgentTaskerCandidate candidate, double distanceKm) {
    }

    /**
     * true neu Tasker ranh luc hen cua viec: khong co gio hen thi khong the loai; FLEXIBLE luon ranh; chua khai khung gio nao
     * thi khong co du lieu de loai (giu); con lai gio hen quy doi ve gio Viet Nam phai roi vao [start,end) cua 1 khung dung thu
     * (TaskerAvailability.dayOfWeek 1 = Thu 2 ... 7 = Chu nhat, trung DayOfWeek.getValue() cua java.time).
     */
    private boolean isFreeAt(TaskSummary task, UrgentTaskerCandidate candidate) {
        if (task.scheduledAt() == null || candidate.availabilityMode() == AvailabilityMode.FLEXIBLE
                || candidate.availability().isEmpty()) {
            return true;
        }
        LocalDateTime local = LocalDateTime.ofInstant(task.scheduledAt(), AppTimeZone.VIETNAM);
        int dayOfWeek = local.getDayOfWeek().getValue();
        LocalTime time = local.toLocalTime();
        return candidate.availability().stream().anyMatch((TaskerMatchCandidateSummary.AvailabilitySlot slot) ->
                slot.dayOfWeek() == dayOfWeek && !time.isBefore(slot.startTime()) && time.isBefore(slot.endTime()));
    }
}
