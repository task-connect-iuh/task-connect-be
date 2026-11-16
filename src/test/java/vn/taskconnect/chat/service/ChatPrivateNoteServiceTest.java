package vn.taskconnect.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.taskconnect.chat.dto.response.ChatPrivateNoteResponse;
import vn.taskconnect.chat.repository.ChatPrivateNoteRepository;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskApplicationParties;

/** Ghi chu rieng trong hoi thoai (2026-11-09): chi 2 ben doc/ghi, noi dung rong thi xoa, cat khoang trang dau-cuoi. */
class ChatPrivateNoteServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-09T08:00:00Z");

    private ChatPrivateNoteRepository noteRepository;
    private TaskFacade taskFacade;
    private ChatPrivateNoteService service;

    private final UUID posterId = UUID.randomUUID();
    private final UUID taskerId = UUID.randomUUID();
    private final UUID applicationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        noteRepository = mock(ChatPrivateNoteRepository.class);
        taskFacade = mock(TaskFacade.class);
        service = new ChatPrivateNoteService(noteRepository, taskFacade, Clock.fixed(NOW, ZoneOffset.UTC));
        when(taskFacade.getApplicationParties(applicationId)).thenReturn(Optional.of(parties()));
    }

    @Test
    void should_returnEmptyNote_when_noneSavedYet() {
        when(noteRepository.findByApplicationIdAndAccountId(applicationId, posterId)).thenReturn(Optional.empty());

        ChatPrivateNoteResponse response = service.getNote(applicationId, posterId);

        assertThat(response.content()).isEmpty();
        assertThat(response.updatedAt()).isNull();
    }

    @Test
    void should_upsertStrippedContent_when_partySaves() {
        ChatPrivateNoteResponse response = service.saveNote(applicationId, taskerId, "  Ma cong 1234\nDau xe hem  ");

        verify(noteRepository).upsertContent(any(UUID.class), eq(applicationId), eq(taskerId),
                eq("Ma cong 1234\nDau xe hem"), eq(NOW));
        assertThat(response.content()).isEqualTo("Ma cong 1234\nDau xe hem");
        assertThat(response.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void should_deleteNote_when_contentBlank() {
        ChatPrivateNoteResponse response = service.saveNote(applicationId, posterId, "   \n ");

        verify(noteRepository).deleteByApplicationIdAndAccountId(applicationId, posterId);
        verify(noteRepository, never()).upsertContent(any(UUID.class), any(UUID.class), any(UUID.class), anyString(),
                any(Instant.class));
        assertThat(response.content()).isEmpty();
    }

    @Test
    void should_rejectOutsider_on_readAndWrite() {
        UUID outsider = UUID.randomUUID();

        assertThatThrownBy(() -> service.getNote(applicationId, outsider)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.saveNote(applicationId, outsider, "x")).isInstanceOf(BusinessException.class);
        verify(noteRepository, never()).findByApplicationIdAndAccountId(any(), any());
    }

    /** Application mau voi posterId/taskerId co dinh - trang thai khong anh huong ghi chu. */
    private TaskApplicationParties parties() {
        return new TaskApplicationParties(applicationId, UUID.randomUUID(), "Sua voi nuoc", posterId, "A", null,
                taskerId, "B", null, TaskApplicationStatus.PENDING, NOW, TaskStatus.OPEN);
    }
}
