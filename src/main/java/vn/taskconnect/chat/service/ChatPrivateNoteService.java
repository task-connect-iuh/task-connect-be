package vn.taskconnect.chat.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.chat.dto.response.ChatPrivateNoteResponse;
import vn.taskconnect.chat.repository.ChatPrivateNoteRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.dto.TaskApplicationParties;

/**
 * Ghi chu rieng cua tung ben trong 1 hoi thoai (quyet dinh nguoi dung 2026-11-09). Moi Poster/Tasker
 * chi doc/ghi ghi chu cua chinh minh - khong co duong nao tra ghi chu cho doi phuong hay Admin, va
 * ghi chu khong phai can cu khieu nai. Khong phu thuoc trang thai kenh/application: hoi thoai da dong
 * hay chua co kenh van ghi chu duoc (chi la ghi nho ca nhan, khong anh huong doi phuong).
 */
@Service
public class ChatPrivateNoteService {

    private final ChatPrivateNoteRepository noteRepository;
    private final TaskFacade taskFacade;
    private final Clock clock;

    public ChatPrivateNoteService(ChatPrivateNoteRepository noteRepository, TaskFacade taskFacade, Clock clock) {
        this.noteRepository = noteRepository;
        this.taskFacade = taskFacade;
        this.clock = clock;
    }

    /** Doc ghi chu cua accountId cho 1 hoi thoai - tra content rong neu chua tung ghi; 403 neu khong phai 1 trong 2 ben. */
    @Transactional(readOnly = true)
    public ChatPrivateNoteResponse getNote(UUID applicationId, UUID accountId) {
        requireParty(applicationId, accountId);
        return noteRepository.findByApplicationIdAndAccountId(applicationId, accountId)
                .map(note -> new ChatPrivateNoteResponse(note.getContent(), note.getUpdatedAt()))
                .orElseGet(() -> new ChatPrivateNoteResponse("", null));
    }

    /**
     * Luu (tao moi hoac ghi de) ghi chu cua accountId cho 1 hoi thoai. Noi dung chi toan khoang trang
     * thi xoa dong thay vi luu chuoi rong. Giu nguyen xuong dong/khoang trang ben trong, chi cat dau-cuoi.
     */
    @Transactional
    public ChatPrivateNoteResponse saveNote(UUID applicationId, UUID accountId, String content) {
        requireParty(applicationId, accountId);
        String trimmed = content == null ? "" : content.strip();
        if (trimmed.isEmpty()) {
            noteRepository.deleteByApplicationIdAndAccountId(applicationId, accountId);
            return new ChatPrivateNoteResponse("", null);
        }
        Instant now = clock.instant();
        noteRepository.upsertContent(UUID.randomUUID(), applicationId, accountId, trimmed, now);
        return new ChatPrivateNoteResponse(trimmed, now);
    }

    /** 404 neu application khong ton tai, 403 neu accountId khong phai Poster/Tasker cua application (cung quy tac ChatService). */
    private void requireParty(UUID applicationId, UUID accountId) {
        TaskApplicationParties parties = taskFacade.getApplicationParties(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (!accountId.equals(parties.posterId()) && !accountId.equals(parties.taskerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_CHANNEL);
        }
    }
}
