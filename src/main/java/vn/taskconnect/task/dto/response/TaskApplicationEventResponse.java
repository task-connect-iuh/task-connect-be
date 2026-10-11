package vn.taskconnect.task.dto.response;

import java.time.Instant;
import vn.taskconnect.task.api.TaskApplicationEventType;
import vn.taskconnect.task.api.TaskApplicationInitiator;

/**
 * 1 moc trong lich su mot don ung tuyen, dung cho banner thong bao tren the ung vien (yeu cau
 * nguoi dung 2026-10-06). FE tu suy ra banner nao dang hien tu danh sach events[] cua
 * TaskApplicationResponse - xem deriveApplicantBanner() o TaskCandidatesPage.tsx.
 * causedByTimeChange chi khac false voi WITHDRAWN/TIME_RECONFIRMED (event do xay ra sau 1 lan
 * Poster doi scheduledAt). isNewSinceLastView chi co y nghia voi CREATED/WITHDRAWN (2 loai
 * "thoang qua", bien mat sau khi Poster roi va quay lai trang) - tinh bang cach so sanh occurredAt
 * voi task_applicant_read_states.last_read_at cua Poster, xem TaskApplicationService.
 */
public record TaskApplicationEventResponse(
        TaskApplicationEventType type,
        Instant occurredAt,
        Long amount,
        TaskApplicationInitiator actor,
        boolean causedByTimeChange,
        boolean isNewSinceLastView
) {
}
