package vn.taskconnect.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.notification.api.NotificationType;
import vn.taskconnect.notification.api.dto.BookingTaskerArrivedNotice;
import vn.taskconnect.notification.api.dto.PriceProposalCreatedNotice;
import vn.taskconnect.notification.api.dto.RescheduleProposalExpiredNotice;
import vn.taskconnect.notification.api.dto.TaskApplicationCreatedNotice;
import vn.taskconnect.notification.api.dto.TaskTimeReconfirmedNotice;
import vn.taskconnect.notification.entity.NotificationItem;
import vn.taskconnect.notification.infrastructure.EmailOtpTemplate;
import vn.taskconnect.notification.infrastructure.EmailSender;
import vn.taskconnect.notification.infrastructure.NotificationRealtimePublisher;
import vn.taskconnect.notification.repository.NotificationItemRepository;

/**
 * Gop thong bao chua doc (V99): "A va N nguoi khac" cho su kien nhieu nguoi cung 1 task, thay ban moi
 * nhat cho de xuat lap lai tren 1 don, va tu danh dau da doc "dang di chuyen" khi Tasker da den noi.
 */
class NotificationFacadeImplMergeTest {

    private static final Instant NOW = Instant.parse("2026-11-04T08:00:00Z");

    private NotificationItemRepository repository;
    private NotificationRealtimePublisher publisher;
    private ChatFacade chatFacade;
    private NotificationFacadeImpl facade;

    private final UUID posterId = UUID.randomUUID();
    private final UUID taskId = UUID.randomUUID();
    private final UUID applicationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repository = mock(NotificationItemRepository.class);
        publisher = mock(NotificationRealtimePublisher.class);
        chatFacade = mock(ChatFacade.class);
        facade = new NotificationFacadeImpl(mock(EmailSender.class), new EmailOtpTemplate(), repository, publisher,
                chatFacade, mock(RecipientRoleResolver.class), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private NotificationItem existing(NotificationType type, UUID appId, int groupCount) {
        NotificationItem item = NotificationItem.create(UUID.randomUUID(), posterId, type, null, "cu", "cu", taskId, appId,
                null, false, NOW.minusSeconds(60));
        try {
            var field = NotificationItem.class.getDeclaredField("groupCount");
            field.setAccessible(true);
            field.setInt(item, groupCount);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        return item;
    }

    @Test
    void should_createNewRow_when_noUnreadRowToMergeInto() {
        facade.notifyTaskApplicationCreated(
                new TaskApplicationCreatedNotice(posterId, taskId, applicationId, "Sửa vòi nước", "Khánh Gia"));

        ArgumentCaptor<NotificationItem> saved = ArgumentCaptor.forClass(NotificationItem.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("Khánh Gia vừa ứng tuyển \"Sửa vòi nước\"");
        assertThat(saved.getValue().getApplicationId()).isEqualTo(applicationId);
        assertThat(saved.getValue().getGroupCount()).isEqualTo(1);
        verify(repository, never()).mergeIfStillUnread(any(), anyInt(), anyInt(), any(), any(), any(), any(), any());
    }

    @Test
    void should_mergeIntoUnreadRow_when_anotherApplicantAppliesToSameTask() {
        NotificationItem open = existing(NotificationType.TASK_APPLICATION_CREATED, UUID.randomUUID(), 2);
        when(repository.findFirstByRecipientAccountIdAndTypeAndTaskIdAndReadAtIsNullOrderByCreatedAtDesc(posterId,
                NotificationType.TASK_APPLICATION_CREATED, taskId)).thenReturn(Optional.of(open));
        when(repository.mergeIfStillUnread(eq(open.getId()), eq(2), eq(3), any(), any(), any(), any(), eq(NOW)))
                .thenReturn(1);

        facade.notifyTaskApplicationCreated(
                new TaskApplicationCreatedNotice(posterId, taskId, applicationId, "Sửa vòi nước", "Khánh Gia"));

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<UUID> targetApplication = ArgumentCaptor.forClass(UUID.class);
        verify(repository).mergeIfStillUnread(eq(open.getId()), eq(2), eq(3), title.capture(), any(),
                targetApplication.capture(), any(), eq(NOW));
        assertThat(title.getValue()).isEqualTo("Khánh Gia và 2 người khác vừa ứng tuyển \"Sửa vòi nước\"");
        // Sau khi gop khong con tro toi 1 don cu the - bam vao mo ca danh sach ung vien.
        assertThat(targetApplication.getValue()).isNull();
        verify(repository, never()).save(any());
        verify(publisher).publishNew(eq(posterId), eq(NotificationType.TASK_APPLICATION_CREATED), eq(taskId),
                eq(applicationId), anyLong());
    }

    @Test
    void should_retryThenCreateNewRow_when_mergeKeepsLosingTheRace() {
        NotificationItem open = existing(NotificationType.TASK_APPLICATION_CREATED, UUID.randomUUID(), 1);
        when(repository.findFirstByRecipientAccountIdAndTypeAndTaskIdAndReadAtIsNullOrderByCreatedAtDesc(any(), any(),
                any())).thenReturn(Optional.of(open));
        when(repository.mergeIfStillUnread(any(), anyInt(), anyInt(), any(), any(), any(), any(), any())).thenReturn(0);

        facade.notifyTaskApplicationCreated(
                new TaskApplicationCreatedNotice(posterId, taskId, applicationId, "Sửa vòi nước", "Khánh Gia"));

        verify(repository, times(3)).mergeIfStillUnread(any(), anyInt(), anyInt(), any(), any(), any(), any(), any());
        verify(repository).save(any(NotificationItem.class));
    }

    @Test
    void should_groupTimeReconfirmed_butSkipMergeWhenPosterAlreadyViewingChannel() {
        when(chatFacade.isViewingChannel(posterId, applicationId)).thenReturn(true);

        facade.notifyTaskTimeReconfirmed(
                new TaskTimeReconfirmedNotice(posterId, taskId, applicationId, "Sửa vòi nước", "Khánh Gia"));

        ArgumentCaptor<NotificationItem> saved = ArgumentCaptor.forClass(NotificationItem.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getReadAt()).isNotNull();
        verify(repository, never())
                .findFirstByRecipientAccountIdAndTypeAndTaskIdAndReadAtIsNullOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void should_replaceUnreadProposal_withLatestAmount_keepingGroupCount() {
        UUID messageId = UUID.randomUUID();
        NotificationItem open = existing(NotificationType.PRICE_PROPOSAL_CREATED, applicationId, 1);
        when(repository.findFirstByRecipientAccountIdAndTypeAndApplicationIdAndReadAtIsNullOrderByCreatedAtDesc(
                posterId, NotificationType.PRICE_PROPOSAL_CREATED, applicationId)).thenReturn(Optional.of(open));
        when(repository.mergeIfStillUnread(eq(open.getId()), eq(1), eq(1), any(), any(), eq(applicationId),
                eq(messageId), eq(NOW))).thenReturn(1);

        facade.notifyPriceProposalCreated(
                new PriceProposalCreatedNotice(posterId, taskId, applicationId, "Sửa vòi nước", "Khánh Gia",
                        380_000L, messageId));

        verify(repository).mergeIfStillUnread(eq(open.getId()), eq(1), eq(1), any(), any(), eq(applicationId),
                eq(messageId), eq(NOW));
        verify(repository, never()).save(any());
    }

    @Test
    void should_markMovingNoticeRead_when_taskerArrives() {
        facade.notifyBookingTaskerArrived(new BookingTaskerArrivedNotice(posterId, taskId, applicationId, "Sửa vòi nước"));

        verify(repository).markReadByApplication(posterId, NotificationType.BOOKING_TASKER_MOVING, applicationId,
                NOW);
        verify(repository).save(any(NotificationItem.class));
    }

    /** De xuat doi gio het han: nguoi gui nhan 1 thong bao moi, ben con lai chi bi danh dau da doc thong bao "de xuat doi gio" cu. */
    @Test
    void should_notifyProposerAndMarkOtherPartyCreatedNoticeRead_when_rescheduleProposalExpires() {
        UUID taskerId = UUID.randomUUID();

        facade.notifyRescheduleProposalExpired(new RescheduleProposalExpiredNotice(posterId, taskerId, taskId,
                applicationId, "Sửa vòi nước", UUID.randomUUID()));

        verify(repository).markReadByApplication(taskerId, NotificationType.RESCHEDULE_PROPOSAL_CREATED, applicationId,
                NOW);
        ArgumentCaptor<NotificationItem> saved = ArgumentCaptor.forClass(NotificationItem.class);
        verify(repository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getRecipientAccountId()).isEqualTo(posterId);
        assertThat(saved.getValue().getType()).isEqualTo(NotificationType.RESCHEDULE_PROPOSAL_EXPIRED);
        assertThat(saved.getValue().getTitle()).isEqualTo("Đề xuất đổi giờ cho \"Sửa vòi nước\" đã hết hạn");
    }
}
