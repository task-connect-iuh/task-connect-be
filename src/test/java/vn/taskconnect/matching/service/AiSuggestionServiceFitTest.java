package vn.taskconnect.matching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.ai.api.AiFacade;
import vn.taskconnect.matching.dto.response.TaskerFitResponse;
import vn.taskconnect.matching.infrastructure.MatchingProperties;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.user.api.UserFacade;

/** Kiem tra do khop cua cac Tasker voi cong viec (2026-11-11): tinh theo luat, mot lan cho ca danh sach, khong goi AI. */
class AiSuggestionServiceFitTest {

    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID NEAR_TASKER = UUID.randomUUID();
    private static final UUID FAR_TASKER = UUID.randomUUID();
    private static final UUID UNKNOWN_TASKER = UUID.randomUUID();

    private final TaskerMatchingService matching = mock(TaskerMatchingService.class);
    private final AiFacade aiFacade = mock(AiFacade.class);
    private final MatchingProperties properties =
            new MatchingProperties(new MatchingProperties.Weights(0.5, 0.3, 0.2, 0.0), 60);
    private final AiSuggestionService service = new AiSuggestionService(matching, mock(TaskFacade.class),
            mock(UserFacade.class), aiFacade, properties, Clock.fixed(Instant.parse("2026-11-11T03:00:00Z"), ZoneOffset.UTC));

    /** Gan + nhieu kinh nghiem + dung lich -> khop cao co ly do; xa + khong ranh + moi vao nghe -> khop thap co nhieu diem luu y; khong goi AI. */
    @Test
    void should_scoreEachTaskerWithReasonsAndConcerns() {
        when(matching.scoreTaskers(eq(TASK_ID), eq(POSTER_ID), any())).thenReturn(Map.of(
                NEAR_TASKER, new RankedCandidate(NEAR_TASKER, 1.4, 10, Boolean.TRUE, 0.78, null, 0.78),
                FAR_TASKER, new RankedCandidate(FAR_TASKER, 22.0, 0, Boolean.FALSE, 0.12, null, 0.12)));

        List<TaskerFitResponse> fits = service.getTaskerFits(TASK_ID, POSTER_ID, List.of(NEAR_TASKER, FAR_TASKER));

        TaskerFitResponse near = fits.get(0);
        assertThat(near.taskerId()).isEqualTo(NEAR_TASKER);
        assertThat(near.fitPercent()).isEqualTo(78);
        assertThat(near.lowFit()).isFalse();
        assertThat(near.reasons()).isNotEmpty();
        assertThat(near.concerns()).isEmpty();
        assertThat(near.distanceKm()).isEqualTo(1.4);

        TaskerFitResponse far = fits.get(1);
        assertThat(far.fitPercent()).isEqualTo(12);
        assertThat(far.lowFit()).isTrue();
        assertThat(far.concerns()).hasSizeGreaterThanOrEqualTo(2);
        verifyNoInteractions(aiFacade);
    }

    /** Tasker khong co trong ket qua cham diem (chua xac minh ky nang nhom nay / thieu vi tri): khong co phan tram, kem 1 diem luu y. */
    @Test
    void should_returnNullPercentWithConcern_when_taskerNotScorable() {
        when(matching.scoreTaskers(eq(TASK_ID), eq(POSTER_ID), any())).thenReturn(Map.of());

        TaskerFitResponse fit = service.getTaskerFits(TASK_ID, POSTER_ID, List.of(UNKNOWN_TASKER)).get(0);

        assertThat(fit.taskerId()).isEqualTo(UNKNOWN_TASKER);
        assertThat(fit.fitPercent()).isNull();
        assertThat(fit.lowFit()).isFalse();
        assertThat(fit.concerns()).hasSize(1);
    }

    /** Id trung chi tra 1 phan tu va chi cham diem mot lan (mot lan goi matching cho ca danh sach). */
    @Test
    void should_deduplicateIdsAndCallMatchingOnce() {
        when(matching.scoreTaskers(eq(TASK_ID), eq(POSTER_ID), any())).thenReturn(Map.of());

        List<TaskerFitResponse> fits = service.getTaskerFits(TASK_ID, POSTER_ID, List.of(NEAR_TASKER, NEAR_TASKER, FAR_TASKER));

        assertThat(fits).hasSize(2);
        verify(matching).scoreTaskers(eq(TASK_ID), eq(POSTER_ID), eq(List.of(NEAR_TASKER, FAR_TASKER)));
    }
}
