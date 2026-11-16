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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.CallSignalType;
import vn.taskconnect.chat.dto.request.CallSignalRequest;
import vn.taskconnect.chat.dto.response.CallPushMessage;
import vn.taskconnect.chat.infrastructure.CallProperties;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.TaskApplicationStatus;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskApplicationParties;

/**
 * Test bao hieu cuoc goi thoai trong app (ChatCallService, 2026-11-16): quyen, cua so cho phep goi, nguoi nhan khong online,
 * BUSY, ACCEPT/REJECT dung nguoi, chuyen tiep OFFER, het thoi gian do chuong va thong diep cuoc goi nho/ket thuc.
 */
class ChatCallServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-16T03:00:00Z");
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID TASKER_ID = UUID.randomUUID();

    private TaskFacade taskFacade;
    private BookingFacade bookingFacade;
    private AdminFacade adminFacade;
    private ChatService chatService;
    private SimpMessagingTemplate messagingTemplate;
    private SimpUserRegistry userRegistry;
    private ChatCallService service;
    private MutableClock clock;

    /** Clock co the tien len de test het thoi gian do chuong. */
    private static final class MutableClock extends Clock {
        private Instant now = NOW;

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @BeforeEach
    void setUp() {
        taskFacade = mock(TaskFacade.class);
        bookingFacade = mock(BookingFacade.class);
        adminFacade = mock(AdminFacade.class);
        chatService = mock(ChatService.class);
        messagingTemplate = mock(SimpMessagingTemplate.class);
        userRegistry = mock(SimpUserRegistry.class);
        clock = new MutableClock();
        when(adminFacade.getBookingStartMovingLeadMinutes()).thenReturn(180L);
        when(adminFacade.getCallRingTimeoutSeconds()).thenReturn(45L);
        when(adminFacade.getCallRingAckTimeoutSeconds()).thenReturn(10L);
        when(taskFacade.getApplicationParties(APPLICATION_ID)).thenReturn(Optional.of(new TaskApplicationParties(
                APPLICATION_ID, UUID.randomUUID(), "Sua nuoc", POSTER_ID, "Poster", null, TASKER_ID, "Tasker", null,
                TaskApplicationStatus.ACCEPTED, NOW.minusSeconds(7200), TaskStatus.ASSIGNED)));
        stubBooking(BookingStatus.MOVING, NOW.plusSeconds(3600));
        setOnline(POSTER_ID, true);
        setOnline(TASKER_ID, true);
        service = new ChatCallService(taskFacade, bookingFacade, adminFacade, chatService, messagingTemplate, userRegistry,
                new CallProperties(null, null, null, null), clock);
    }

    private void stubBooking(BookingStatus status, Instant scheduledAt) {
        BookingSummary booking = mock(BookingSummary.class);
        when(booking.status()).thenReturn(status);
        when(booking.scheduledAt()).thenReturn(scheduledAt);
        when(bookingFacade.findByApplicationId(APPLICATION_ID)).thenReturn(Optional.of(booking));
    }

    private void setOnline(UUID accountId, boolean online) {
        when(userRegistry.getUser(accountId.toString())).thenReturn(online ? mock(SimpUser.class) : null);
    }

    private void send(UUID sender, CallSignalType type, UUID callId, String payload) {
        service.signal(APPLICATION_ID, sender, new CallSignalRequest(type, callId, payload));
    }

    /** Tin da day toi accountId tren "/user/queue/call". */
    private List<CallPushMessage> pushedTo(UUID accountId) {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate, org.mockito.Mockito.atLeast(0)).convertAndSendToUser(eq(accountId.toString()),
                eq("/queue/call"), captor.capture());
        return captor.getAllValues().stream().map(CallPushMessage.class::cast).toList();
    }

    /** INVITE hop le (Tasker goi Poster khi da xuat phat, Poster dang online) day INVITE kem ten nguoi goi cho Poster. */
    @Test
    void should_pushInviteToCallee_when_calleeOnlineAndWindowOpen() {
        UUID callId = UUID.randomUUID();

        send(TASKER_ID, CallSignalType.INVITE, callId, null);

        List<CallPushMessage> toPoster = pushedTo(POSTER_ID);
        assertThat(toPoster).hasSize(1);
        assertThat(toPoster.get(0).type()).isEqualTo(CallSignalType.INVITE);
        assertThat(toPoster.get(0).callId()).isEqualTo(callId);
        assertThat(toPoster.get(0).fromName()).isEqualTo("Tasker");
    }

    /** Nguoi nhan khong mo app: caller nhan UNAVAILABLE va chat co dong cuoc goi nho, khong co INVITE nao. */
    @Test
    void should_pushUnavailableAndPostMissed_when_calleeOffline() {
        setOnline(POSTER_ID, false);

        send(TASKER_ID, CallSignalType.INVITE, UUID.randomUUID(), null);

        assertThat(pushedTo(TASKER_ID)).extracting(CallPushMessage::type).containsExactly(CallSignalType.UNAVAILABLE);
        assertThat(pushedTo(POSTER_ID)).isEmpty();
        verify(chatService).postSystemMessageIfOpen(eq(APPLICATION_ID), anyString());
    }

    /** Booking CONFIRMED con xa gio hen (truoc moc mo khoa xuat phat) thi khong goi duoc. */
    @Test
    void should_throwCallNotAllowed_when_bookingConfirmedBeforeStartWindow() {
        stubBooking(BookingStatus.CONFIRMED, NOW.plusSeconds(24 * 3600));

        assertThatThrownBy(() -> send(TASKER_ID, CallSignalType.INVITE, UUID.randomUUID(), null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CALL_NOT_ALLOWED);
    }

    /** Da bao xong (AWAITING_CONFIRMATION) thi het cua so goi. */
    @Test
    void should_throwCallNotAllowed_when_bookingAwaitingConfirmation() {
        stubBooking(BookingStatus.AWAITING_CONFIRMATION, NOW.plusSeconds(3600));

        assertThatThrownBy(() -> send(POSTER_ID, CallSignalType.INVITE, UUID.randomUUID(), null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CALL_NOT_ALLOWED);
    }

    /** Nguoi la (khong phai Poster/Tasker cua application) bi tu choi. */
    @Test
    void should_throwForbidden_when_strangerSignals() {
        assertThatThrownBy(() -> send(UUID.randomUUID(), CallSignalType.INVITE, UUID.randomUUID(), null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN_CHANNEL);
    }

    /** Client khong duoc tu phat tin chi server moi gui (BUSY/UNAVAILABLE/MISSED). */
    @Test
    void should_rejectServerOnlySignalTypes_fromClient() {
        assertThatThrownBy(() -> send(TASKER_ID, CallSignalType.MISSED, UUID.randomUUID(), null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CALL_STATE_INVALID);
    }

    /** Dang co cuoc goi RINGING giua hai nguoi dang online thi INVITE thu hai nhan BUSY. */
    @Test
    void should_pushBusy_when_anotherCallAlreadyRinging() {
        send(TASKER_ID, CallSignalType.INVITE, UUID.randomUUID(), null);

        send(POSTER_ID, CallSignalType.INVITE, UUID.randomUUID(), null);

        assertThat(pushedTo(POSTER_ID)).extracting(CallPushMessage::type)
                .containsExactly(CallSignalType.INVITE, CallSignalType.BUSY);
    }

    /** Chi callee ACCEPT duoc; caller tu ACCEPT cuoc goi cua minh bi tu choi. */
    @Test
    void should_onlyAllowCalleeToAccept() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);

        assertThatThrownBy(() -> send(TASKER_ID, CallSignalType.ACCEPT, callId, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CALL_STATE_INVALID);

        send(POSTER_ID, CallSignalType.ACCEPT, callId, null);
        assertThat(pushedTo(TASKER_ID)).extracting(CallPushMessage::type).containsExactly(CallSignalType.ACCEPT);
    }

    /** OFFER/CANDIDATE chi duoc chuyen tiep cho ben con lai kem payload nguyen van; callId sai bi tu choi. */
    @Test
    void should_relayOfferWithPayload_andRejectWrongCallId() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);
        send(POSTER_ID, CallSignalType.ACCEPT, callId, null);

        send(TASKER_ID, CallSignalType.OFFER, callId, "{\"sdp\":\"x\"}");

        List<CallPushMessage> toPoster = pushedTo(POSTER_ID);
        assertThat(toPoster.get(toPoster.size() - 1).type()).isEqualTo(CallSignalType.OFFER);
        assertThat(toPoster.get(toPoster.size() - 1).payload()).isEqualTo("{\"sdp\":\"x\"}");
        assertThatThrownBy(() -> send(TASKER_ID, CallSignalType.OFFER, UUID.randomUUID(), "{}"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CALL_STATE_INVALID);
    }

    /** Caller huy khi dang do chuong: callee nhan CANCEL va chat ghi cuoc goi nho. */
    @Test
    void should_pushCancelAndPostMissed_when_callerCancelsWhileRinging() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);

        send(TASKER_ID, CallSignalType.CANCEL, callId, null);

        assertThat(pushedTo(POSTER_ID)).extracting(CallPushMessage::type)
                .containsExactly(CallSignalType.INVITE, CallSignalType.CANCEL);
        verify(chatService).postSystemMessageIfOpen(eq(APPLICATION_ID), anyString());
    }

    /** Ket thuc cuoc goi da noi may ghi 1 dong thoi luong, khong ghi cuoc goi nho. */
    @Test
    void should_postDurationMessage_when_activeCallEnds() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);
        send(POSTER_ID, CallSignalType.ACCEPT, callId, null);
        clock.now = NOW.plusSeconds(125);

        send(TASKER_ID, CallSignalType.END, callId, null);

        verify(chatService).postSystemMessageIfOpen(APPLICATION_ID, "Cuộc gọi đã kết thúc, thời lượng 2 phút 5 giây.");
    }

    /** Qua thoi gian do chuong ma khong ai nghe: ca hai ben nhan MISSED va chat ghi cuoc goi nho. */
    @Test
    void should_pushMissedToBoth_when_ringTimeoutPasses() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);
        send(POSTER_ID, CallSignalType.RINGING, callId, null);
        clock.now = NOW.plusSeconds(46);

        service.sweepStaleCalls();

        assertThat(pushedTo(TASKER_ID)).extracting(CallPushMessage::type)
                .containsExactly(CallSignalType.RINGING, CallSignalType.MISSED);
        assertThat(pushedTo(POSTER_ID)).extracting(CallPushMessage::type)
                .containsExactly(CallSignalType.INVITE, CallSignalType.MISSED);
        verify(chatService).postSystemMessageIfOpen(eq(APPLICATION_ID), anyString());
    }

    /** May nguoi nhan xac nhan RINGING: nguoi goi nhan RINGING dung 1 lan (xac nhan lap lai bi bo qua). */
    @Test
    void should_relayRingingOnce_when_calleeAcknowledges() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);

        send(POSTER_ID, CallSignalType.RINGING, callId, null);
        send(POSTER_ID, CallSignalType.RINGING, callId, null);

        assertThat(pushedTo(TASKER_ID)).extracting(CallPushMessage::type).containsExactly(CallSignalType.RINGING);
        assertThatThrownBy(() -> send(TASKER_ID, CallSignalType.RINGING, callId, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CALL_STATE_INVALID);
    }

    /** May nguoi nhan khong xac nhan trong 10 giay (app o nen): nguoi goi nhan UNAVAILABLE, nguoi nhan nhan CANCEL, chat ghi cuoc goi nho. */
    @Test
    void should_pushUnavailable_when_calleeDoesNotAcknowledgeInTime() {
        send(TASKER_ID, CallSignalType.INVITE, UUID.randomUUID(), null);
        clock.now = NOW.plusSeconds(11);

        service.sweepStaleCalls();

        assertThat(pushedTo(TASKER_ID)).extracting(CallPushMessage::type).containsExactly(CallSignalType.UNAVAILABLE);
        assertThat(pushedTo(POSTER_ID)).extracting(CallPushMessage::type)
                .containsExactly(CallSignalType.INVITE, CallSignalType.CANCEL);
        verify(chatService).postSystemMessageIfOpen(eq(APPLICATION_ID), anyString());
    }

    /** Chua het thoi gian do chuong thi quet khong dong cuoc goi. */
    @Test
    void should_keepCall_when_ringTimeoutNotYetPassed() {
        UUID callId = UUID.randomUUID();
        send(TASKER_ID, CallSignalType.INVITE, callId, null);
        send(POSTER_ID, CallSignalType.RINGING, callId, null);
        clock.now = NOW.plusSeconds(10);

        service.sweepStaleCalls();

        verify(chatService, never()).postSystemMessageIfOpen(any(), anyString());
        assertThat(pushedTo(TASKER_ID)).extracting(CallPushMessage::type).containsExactly(CallSignalType.RINGING);
    }

    /** May chu ICE: chi STUN khi chua cau hinh TURN, quyen kiem tra giong signal(). */
    @Test
    void should_returnStunOnly_when_turnNotConfigured() {
        assertThat(service.iceServers(APPLICATION_ID, TASKER_ID).iceServers()).hasSize(1);
        assertThat(service.iceServers(APPLICATION_ID, TASKER_ID).iceServers().get(0).urls())
                .containsExactly("stun:stun.l.google.com:19302");
        assertThatThrownBy(() -> service.iceServers(APPLICATION_ID, UUID.randomUUID()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN_CHANNEL);
    }
}
