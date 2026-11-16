package vn.taskconnect.matching.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.user.api.AvailabilityMode;
import vn.taskconnect.user.api.dto.TaskerMatchCandidateSummary.AvailabilitySlot;
import vn.taskconnect.user.api.dto.UrgentTaskerCandidate;

/**
 * Kiem tra UrgentTaskerSelector (2026-11-15): loc theo ban kinh, lich ranh, trung gio, xep theo khoang cach va gioi han so nguoi.
 * Viec o (10.7769, 106.7009) - trung tam Quan 1 TP.HCM; Tasker dat lech kinh do ~0.01 do (~1.1 km moi 0.01).
 */
class UrgentTaskerSelectorTest {

    private static final UUID POSTER_ID = UUID.randomUUID();
    // 2026-11-16 (Thu Hai) 14:00 gio Viet Nam = 07:00Z.
    private static final Instant SCHEDULED_AT = Instant.parse("2026-11-16T07:00:00Z");

    private final UrgentTaskerSelector selector = new UrgentTaskerSelector();
    private final TaskSummary task = new TaskSummary(UUID.randomUUID(), POSTER_ID, UUID.randomUUID(), TaskStatus.OPEN,
            "Sua o cam", "Mo ta", "12 Nguyen Hue", new BigDecimal("10.7769000"), new BigDecimal("106.7009000"), 300000L,
            SCHEDULED_AT);

    /** Dung 1 ung vien cach viec khoang (lngOffset * 111) km, mac dinh khong gioi han ban kinh, FLEXIBLE. */
    private UrgentTaskerCandidate candidate(UUID id, double lngOffset, Integer radiusKm, AvailabilityMode mode,
            List<AvailabilitySlot> slots) {
        return new UrgentTaskerCandidate(id, new BigDecimal("10.7769000"),
                new BigDecimal("106.7009000").add(BigDecimal.valueOf(lngOffset)), radiusKm, mode, slots);
    }

    private UrgentTaskerCandidate near(UUID id, double lngOffset) {
        return candidate(id, lngOffset, null, AvailabilityMode.FLEXIBLE, List.of());
    }

    // Xep theo khoang cach tang dan, gan nhat dung dau.
    @Test
    void should_sortByDistanceAscending_when_selecting() {
        UUID far = UUID.randomUUID();
        UUID close = UUID.randomUUID();
        UUID mid = UUID.randomUUID();

        List<UUID> result = selector.select(task, List.of(near(far, 0.05), near(close, 0.001), near(mid, 0.02)), POSTER_ID,
                id -> false, 50);

        assertThat(result).containsExactly(close, mid, far);
    }

    // Gioi han N: chi lay N nguoi gan nhat.
    @Test
    void should_capAtLimit_when_moreCandidatesThanLimit() {
        List<UrgentTaskerCandidate> many = new ArrayList<>();
        for (int i = 1; i <= 80; i++) {
            many.add(near(UUID.randomUUID(), i * 0.001));
        }

        List<UUID> result = selector.select(task, many, POSTER_ID, id -> false, 50);

        assertThat(result).hasSize(50);
        assertThat(result).containsExactlyElementsOf(many.subList(0, 50).stream().map(UrgentTaskerCandidate::accountId).toList());
        assertThat(selector.select(task, many, POSTER_ID, id -> false, 0)).isEmpty();
    }

    // Ngoai ban kinh uu tien cua Tasker thi bi loai; trong ban kinh hoac khong gioi han (null) thi giu.
    @Test
    void should_dropTaskersOutsidePreferredRadius_when_filtering() {
        UUID inside = UUID.randomUUID();
        UUID outside = UUID.randomUUID();
        UUID unlimited = UUID.randomUUID();

        // 0.05 do kinh ~ 5.5 km: ban kinh 10 km giu, ban kinh 2 km loai.
        List<UUID> result = selector.select(task, List.of(
                candidate(inside, 0.05, 10, AvailabilityMode.FLEXIBLE, List.of()),
                candidate(outside, 0.05, 2, AvailabilityMode.FLEXIBLE, List.of()),
                candidate(unlimited, 0.05, null, AvailabilityMode.FLEXIBLE, List.of())), POSTER_ID, id -> false, 50);

        assertThat(result).containsExactlyInAnyOrder(inside, unlimited);
    }

    // Chua khai toa do thi khong kiem tra duoc khoang cach -> loai; chinh Poster cung bi loai.
    @Test
    void should_dropTaskersWithoutCoordinatesAndThePoster_when_filtering() {
        UUID noCoords = UUID.randomUUID();
        UUID ok = UUID.randomUUID();

        List<UUID> result = selector.select(task, List.of(
                new UrgentTaskerCandidate(noCoords, null, null, null, AvailabilityMode.FLEXIBLE, List.of()),
                near(POSTER_ID, 0.001),
                near(ok, 0.002)), POSTER_ID, id -> false, 50);

        assertThat(result).containsExactly(ok);
    }

    // Lich ranh: FLEXIBLE luon ranh; CUSTOM chi giu neu gio hen (Thu Hai 14:00 VN) roi vao 1 khung dung thu; chua khai gi thi giu.
    @Test
    void should_filterByAvailability_when_taskerDeclaredSchedule() {
        UUID flexible = UUID.randomUUID();
        UUID matchingSlot = UUID.randomUUID();
        UUID wrongDay = UUID.randomUUID();
        UUID wrongTime = UUID.randomUUID();
        UUID nothingDeclared = UUID.randomUUID();

        List<UUID> result = selector.select(task, List.of(
                candidate(flexible, 0.001, null, AvailabilityMode.FLEXIBLE, List.of()),
                candidate(matchingSlot, 0.002, null, AvailabilityMode.CUSTOM,
                        List.of(new AvailabilitySlot(1, LocalTime.of(13, 0), LocalTime.of(17, 0)))), // Thu Hai 13-17h
                candidate(wrongDay, 0.003, null, AvailabilityMode.CUSTOM,
                        List.of(new AvailabilitySlot(2, LocalTime.of(8, 0), LocalTime.of(20, 0)))), // Thu Ba
                candidate(wrongTime, 0.004, null, AvailabilityMode.CUSTOM,
                        List.of(new AvailabilitySlot(1, LocalTime.of(8, 0), LocalTime.of(12, 0)))), // Thu Hai sang
                candidate(nothingDeclared, 0.005, null, null, List.of())), POSTER_ID, id -> false, 50);

        assertThat(result).containsExactly(flexible, matchingSlot, nothingDeclared);
    }

    // Tasker dang co viec da nhan trung gio bi bo qua, va nguoi ke tiep duoc lay thay de van du N nguoi.
    @Test
    void should_skipConflictedTaskersAndBackfill_when_selecting() {
        UUID busy = UUID.randomUUID();
        UUID free1 = UUID.randomUUID();
        UUID free2 = UUID.randomUUID();

        List<UUID> result = selector.select(task, List.of(near(busy, 0.001), near(free1, 0.002), near(free2, 0.003)),
                POSTER_ID, Set.of(busy)::contains, 2);

        assertThat(result).containsExactly(free1, free2);
    }
}
