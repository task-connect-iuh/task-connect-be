package vn.taskconnect.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatMessageType;
import vn.taskconnect.chat.api.ProposalStatus;
import vn.taskconnect.chat.entity.ChatChannel;
import vn.taskconnect.chat.entity.ChatMessage;
import vn.taskconnect.chat.infrastructure.ChatRescheduleProposalRealtimePublisher;
import vn.taskconnect.chat.repository.ChatChannelReadStateRepository;
import vn.taskconnect.chat.repository.ChatChannelRepository;
import vn.taskconnect.chat.repository.ChatMessageAttachmentRepository;
import vn.taskconnect.chat.repository.ChatMessageReactionRepository;
import vn.taskconnect.chat.repository.ChatMessageRepository;
import vn.taskconnect.chat.repository.ChatPinnedMessageRepository;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskApplicationParties;
import vn.taskconnect.task.api.TaskApplicationStatus;

/**
 * Test quet de xuat doi lich het han (ChatService.sweepExpiredRescheduleProposals(), 2026-11-16): de xuat bi dong khi sat
 * gio hen, khi gio de xuat da qua, hoac khi booking da qua CONFIRMED; con xa gio hen va booking van CONFIRMED thi giu nguyen.
 */
class ChatServiceRescheduleExpiryTest {

    private static final Instant NOW = Instant.parse("2026-11-16T03:00:00Z");
    private static final long LEAD_MINUTES = 60;
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID CHANNEL_ID = UUID.randomUUID();

    private ChatChannelRepository channelRepository;
    private ChatMessageRepository messageRepository;
    private BookingFacade bookingFacade;
    private TaskFacade taskFacade;
    private ChatRescheduleProposalRealtimePublisher realtimePublisher;
    private ChatService service;

    /** Dung ChatService voi toan mock, chi stub nhung gi sweepExpiredRescheduleProposals() cham toi. */
    @BeforeEach
    void setUp() {
        channelRepository = mock(ChatChannelRepository.class);
        messageRepository = mock(ChatMessageRepository.class);
        bookingFacade = mock(BookingFacade.class);
        taskFacade = mock(TaskFacade.class);
        realtimePublisher = mock(ChatRescheduleProposalRealtimePublisher.class);
        // save() tra lai chinh doi tuong duoc luu, de tin SYSTEM ket qua sinh ra khong bi null.
        when(messageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        AdminFacade adminFacade = mock(AdminFacade.class);
        when(adminFacade.getRescheduleProposalExpiryLeadMinutes()).thenReturn(LEAD_MINUTES);
        service = new ChatService(channelRepository, messageRepository, mock(ChatMessageAttachmentRepository.class),
                mock(ChatMessageReactionRepository.class), mock(ChatPinnedMessageRepository.class),
                mock(ChatChannelReadStateRepository.class), null, null, adminFacade, taskFacade,
                mock(SimpUserRegistry.class), bookingFacade, mock(SimpMessagingTemplate.class),
                mock(ApplicationEventPublisher.class), realtimePublisher, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** Tao 1 de xuat PROPOSED o kenh OPEN cua APPLICATION_ID va stub booking tuong ung. */
    private ChatMessage stubProposal(Instant proposedTime, BookingStatus status, Instant scheduledAt) {
        ChatMessage proposal = ChatMessage.rescheduleProposal(UUID.randomUUID(), CHANNEL_ID, UUID.randomUUID(), null,
                proposedTime, NOW.minusSeconds(600));
        when(messageRepository.findByMessageTypeAndProposalStatus(ChatMessageType.RESCHEDULE_PROPOSAL,
                ProposalStatus.PROPOSED)).thenReturn(List.of(proposal));
        when(channelRepository.findById(CHANNEL_ID))
                .thenReturn(Optional.of(ChatChannel.open(CHANNEL_ID, APPLICATION_ID, NOW.minusSeconds(3600))));
        BookingSummary booking = mock(BookingSummary.class);
        when(booking.status()).thenReturn(status);
        when(booking.scheduledAt()).thenReturn(scheduledAt);
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(booking));
        when(taskFacade.getApplicationParties(APPLICATION_ID)).thenReturn(Optional.of(new TaskApplicationParties(
                APPLICATION_ID, UUID.randomUUID(), "Sua nuoc", UUID.randomUUID(), "Poster", null, UUID.randomUUID(),
                "Tasker", null, TaskApplicationStatus.ACCEPTED, NOW.minusSeconds(7200), TaskStatus.ASSIGNED)));
        return proposal;
    }

    /** Con 30 phut toi gio hen (< 60 phut lead) thi het han. */
    @Test
    void should_expire_when_withinLeadWindowOfCurrentSchedule() {
        ChatMessage proposal = stubProposal(NOW.plusSeconds(86_400), BookingStatus.CONFIRMED, NOW.plusSeconds(30 * 60));

        int expired = service.sweepExpiredRescheduleProposals();

        assertThat(expired).isEqualTo(1);
        assertThat(proposal.getProposalStatus()).isEqualTo(ProposalStatus.EXPIRED);
        verify(realtimePublisher).publishProposalChange(any(), any());
    }

    /** Gio duoc de xuat da qua (nhu ca 05:00 so voi 10:00 trong anh bao loi) thi het han du con xa gio hen. */
    @Test
    void should_expire_when_proposedTimeAlreadyPassed() {
        ChatMessage proposal = stubProposal(NOW.minusSeconds(3600), BookingStatus.CONFIRMED, NOW.plusSeconds(86_400));

        assertThat(service.sweepExpiredRescheduleProposals()).isEqualTo(1);
        assertThat(proposal.getProposalStatus()).isEqualTo(ProposalStatus.EXPIRED);
    }

    /** De xuat cu treo tren booking da WORKING (du lieu truoc khi co chan) duoc don luon. */
    @Test
    void should_expire_when_bookingAlreadyPastConfirmed() {
        ChatMessage proposal = stubProposal(NOW.plusSeconds(86_400), BookingStatus.WORKING, NOW.plusSeconds(86_400));

        assertThat(service.sweepExpiredRescheduleProposals()).isEqualTo(1);
        assertThat(proposal.getProposalStatus()).isEqualTo(ProposalStatus.EXPIRED);
    }

    /** Con xa gio hen, gio de xuat o tuong lai, booking CONFIRMED thi giu PROPOSED va khong publish. */
    @Test
    void should_keepProposed_when_farFromScheduleAndStillConfirmed() {
        ChatMessage proposal = stubProposal(NOW.plusSeconds(2 * 86_400), BookingStatus.CONFIRMED, NOW.plusSeconds(86_400));

        assertThat(service.sweepExpiredRescheduleProposals()).isZero();
        assertThat(proposal.getProposalStatus()).isEqualTo(ProposalStatus.PROPOSED);
        verify(realtimePublisher, never()).publishProposalChange(any(), any());
    }
}
