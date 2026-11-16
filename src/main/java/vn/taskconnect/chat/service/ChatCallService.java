package vn.taskconnect.chat.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Service;
import vn.taskconnect.admin.api.AdminFacade;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.CallSignalType;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.chat.dto.request.CallSignalRequest;
import vn.taskconnect.chat.dto.response.CallPushMessage;
import vn.taskconnect.chat.dto.response.IceServersResponse;
import vn.taskconnect.chat.infrastructure.CallProperties;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.dto.TaskApplicationParties;

/**
 * Bao hieu cuoc goi thoai trong app giua Poster va Tasker cua 1 booking (WebRTC, 2026-11-16, quyet dinh nguoi dung:
 * chi do chuong khi nguoi nhan dang mo app). Server KHONG chuyen am thanh - chi chuyen tiep tin bao hieu (SDP/ICE) giua
 * hai ben va giu trang thai cuoc goi trong bo nho (1 cuoc/application, du cho monolith 1 tien trinh; mat khi restart,
 * client tu ket thuc khi mat tin bao hieu). Client gui qua REST (cung quy uoc Chat: client chi SUBSCRIBE), server day lai
 * qua "/user/queue/call". Chi cho goi khi: dung Poster/Tasker cua application, booking ton tai va trong cua so
 * (xem requireCallWindowOpen()). Cuoc goi nho / ket thuc sinh SYSTEM message vao kenh chat.
 */
@Service
public class ChatCallService {

    /** Trang thai 1 cuoc goi: RINGING = da gui INVITE, chua ai nghe; ACTIVE = callee da ACCEPT. */
    private enum State { RINGING, ACTIVE }

    /** Cuoc goi dang ton tai cua 1 application - chi 1 cuoc tai 1 thoi diem (neu dang goi thi INVITE moi nhan BUSY). */
    private static final class ActiveCall {
        private final UUID callId;
        private final UUID callerId;
        private final UUID calleeId;
        private final Instant startedAt;
        private volatile State state = State.RINGING;
        private volatile Instant answeredAt;
        /** Luc may nguoi nhan xac nhan RINGING (app o tien canh, da hien man cuoc goi den) - null neu chua xac nhan. */
        private volatile Instant ringingAckAt;

        private ActiveCall(UUID callId, UUID callerId, UUID calleeId, Instant startedAt) {
            this.callId = callId;
            this.callerId = callerId;
            this.calleeId = calleeId;
            this.startedAt = startedAt;
        }

        /** accountId con lai cua cuoc goi so voi accountId da cho. */
        private UUID otherOf(UUID accountId) {
            return accountId.equals(callerId) ? calleeId : callerId;
        }

        private boolean involves(UUID accountId) {
            return accountId.equals(callerId) || accountId.equals(calleeId);
        }
    }

    /**
     * Luoi an toan: cuoc goi ACTIVE ton tai qua lau (client treo/mat mang khong gui END) bi don. 4 gio la con so SUY LUAN,
     * khong phai ngưỡng nghiệp vụ - chi de bo nho khong giu mai trang thai chet.
     */
    private static final Duration MAX_ACTIVE_DURATION = Duration.ofHours(4);

    private final Map<UUID, ActiveCall> calls = new ConcurrentHashMap<>();
    private final Object lock = new Object();

    private final TaskFacade taskFacade;
    private final BookingFacade bookingFacade;
    private final AdminFacade adminFacade;
    private final ChatService chatService;
    private final SimpMessagingTemplate messagingTemplate;
    private final SimpUserRegistry simpUserRegistry;
    private final CallProperties callProperties;
    private final Clock clock;

    public ChatCallService(TaskFacade taskFacade, BookingFacade bookingFacade, AdminFacade adminFacade,
            ChatService chatService, SimpMessagingTemplate messagingTemplate, SimpUserRegistry simpUserRegistry,
            CallProperties callProperties, Clock clock) {
        this.taskFacade = taskFacade;
        this.bookingFacade = bookingFacade;
        this.adminFacade = adminFacade;
        this.chatService = chatService;
        this.messagingTemplate = messagingTemplate;
        this.simpUserRegistry = simpUserRegistry;
        this.callProperties = callProperties;
        this.clock = clock;
    }

    /**
     * May chu ICE cho client dung RTCPeerConnection: STUN luon co, TURN chi them khi da cau hinh (CallProperties.hasTurn()).
     * Kiem tra quyen + cua so goi giong signal() de khong lo credential TURN cho nguoi khong lien quan.
     */
    public IceServersResponse iceServers(UUID applicationId, UUID accountId) {
        TaskApplicationParties parties = requireParties(applicationId, accountId);
        requireCallWindowOpen(parties);
        List<IceServersResponse.IceServer> servers = new ArrayList<>();
        servers.add(new IceServersResponse.IceServer(callProperties.stunUrls(), null, null));
        if (callProperties.hasTurn()) {
            servers.add(new IceServersResponse.IceServer(callProperties.turnUrls(), callProperties.turnUsername(),
                    callProperties.turnCredential()));
        }
        return new IceServersResponse(servers);
    }

    /**
     * Xu ly 1 tin bao hieu tu client: kiem tra quyen, chuyen tiep cho ben con lai va cap nhat trang thai cuoc goi
     * (INVITE tao cuoc goi, ACCEPT/REJECT/CANCEL/END dong hoac chuyen trang thai, OFFER/ANSWER/CANDIDATE chi chuyen tiep).
     * Cac loai chi server moi duoc phat (BUSY/UNAVAILABLE/MISSED) bi tu choi.
     */
    public void signal(UUID applicationId, UUID senderId, CallSignalRequest request) {
        TaskApplicationParties parties = requireParties(applicationId, senderId);
        CallSignalType type = request.type();
        if (type == CallSignalType.BUSY || type == CallSignalType.UNAVAILABLE || type == CallSignalType.MISSED) {
            throw new BusinessException(ErrorCode.CALL_STATE_INVALID);
        }
        synchronized (lock) {
            if (type == CallSignalType.INVITE) {
                requireCallWindowOpen(parties);
                invite(parties, senderId, request.callId());
                return;
            }
            ActiveCall call = calls.get(applicationId);
            if (call == null || !call.callId.equals(request.callId()) || !call.involves(senderId)) {
                throw new BusinessException(ErrorCode.CALL_STATE_INVALID);
            }
            UUID other = call.otherOf(senderId);
            switch (type) {
                case ACCEPT -> {
                    requireCallee(call, senderId);
                    call.state = State.ACTIVE;
                    call.answeredAt = clock.instant();
                    push(other, new CallPushMessage(type, applicationId, call.callId, senderId,
                            nameOf(parties, senderId), null));
                }
                case REJECT -> {
                    requireCallee(call, senderId);
                    calls.remove(applicationId);
                    push(other, new CallPushMessage(type, applicationId, call.callId, senderId,
                            nameOf(parties, senderId), null));
                }
                case CANCEL -> {
                    requireCaller(call, senderId);
                    calls.remove(applicationId);
                    push(other, new CallPushMessage(type, applicationId, call.callId, senderId,
                            nameOf(parties, senderId), null));
                    postMissed(applicationId, parties, call);
                }
                case END -> {
                    calls.remove(applicationId);
                    push(other, new CallPushMessage(type, applicationId, call.callId, senderId,
                            nameOf(parties, senderId), null));
                    if (call.state == State.ACTIVE && call.answeredAt != null) {
                        chatService.postSystemMessageIfOpen(applicationId, ChatSystemMessages.callEnded(
                                Math.max(0, Duration.between(call.answeredAt, clock.instant()).toSeconds())));
                    } else {
                        postMissed(applicationId, parties, call);
                    }
                }
                case RINGING -> {
                    requireCallee(call, senderId);
                    if (call.ringingAckAt == null) {
                        call.ringingAckAt = clock.instant();
                        push(other, new CallPushMessage(type, applicationId, call.callId, senderId,
                                nameOf(parties, senderId), null));
                    }
                }
                case OFFER, ANSWER, CANDIDATE -> push(other, new CallPushMessage(type, applicationId, call.callId,
                        senderId, nameOf(parties, senderId), request.payload()));
                default -> throw new BusinessException(ErrorCode.CALL_STATE_INVALID);
            }
        }
    }

    /**
     * Quet dinh ky (ChatCallSweepJob): cuoc goi chua duoc may nguoi nhan xac nhan RINGING trong call_ring_ack_timeout_seconds
     * (app o nen/khong mo) -> UNAVAILABLE cho nguoi goi, CANCEL cho nguoi nhan (de may ho bo qua neu thuc day muon) + cuoc goi
     * nho; cuoc goi RINGING qua call_ring_timeout_seconds -> MISSED cho ca hai ben + cuoc goi nho; cuoc goi ACTIVE qua
     * MAX_ACTIVE_DURATION -> don im lang (END cho ca hai ben).
     */
    public void sweepStaleCalls() {
        Instant now = clock.instant();
        Duration ringTimeout = Duration.ofSeconds(adminFacade.getCallRingTimeoutSeconds());
        Duration ackTimeout = Duration.ofSeconds(adminFacade.getCallRingAckTimeoutSeconds());
        synchronized (lock) {
            for (Map.Entry<UUID, ActiveCall> entry : calls.entrySet()) {
                UUID applicationId = entry.getKey();
                ActiveCall call = entry.getValue();
                boolean ackExpired = call.state == State.RINGING && call.ringingAckAt == null
                        && now.isAfter(call.startedAt.plus(ackTimeout));
                if (ackExpired) {
                    calls.remove(applicationId);
                    push(call.callerId, new CallPushMessage(CallSignalType.UNAVAILABLE, applicationId, call.callId,
                            null, null, null));
                    push(call.calleeId, new CallPushMessage(CallSignalType.CANCEL, applicationId, call.callId,
                            null, null, null));
                    taskFacade.getApplicationParties(applicationId)
                            .ifPresent(parties -> postMissed(applicationId, parties, call));
                    continue;
                }
                boolean ringExpired = call.state == State.RINGING && now.isAfter(call.startedAt.plus(ringTimeout));
                boolean activeTooLong = call.state == State.ACTIVE && now.isAfter(call.startedAt.plus(MAX_ACTIVE_DURATION));
                if (!ringExpired && !activeTooLong) {
                    continue;
                }
                calls.remove(applicationId);
                CallSignalType type = ringExpired ? CallSignalType.MISSED : CallSignalType.END;
                CallPushMessage message = new CallPushMessage(type, applicationId, call.callId, null, null, null);
                push(call.callerId, message);
                push(call.calleeId, message);
                if (ringExpired) {
                    taskFacade.getApplicationParties(applicationId)
                            .ifPresent(parties -> postMissed(applicationId, parties, call));
                }
            }
        }
    }

    /**
     * INVITE: ben goi (caller) moi cuoc goi toi ben con lai. Neu callee khong online -> UNAVAILABLE cho caller + SYSTEM
     * message cuoc goi nho; neu da co cuoc goi khac cua application nay va ca hai ben van online -> BUSY cho caller; nguoc lai
     * tao cuoc goi RINGING va day INVITE cho callee.
     */
    private void invite(TaskApplicationParties parties, UUID callerId, UUID callId) {
        UUID applicationId = parties.applicationId();
        UUID calleeId = callerId.equals(parties.posterId()) ? parties.taskerId() : parties.posterId();
        ActiveCall existing = calls.get(applicationId);
        if (existing != null) {
            // Cuoc goi cu cua 1 ben da mat ket noi (client chet khong gui END) thi don de khong chan cuoc goi moi mai mai.
            boolean stale = !isOnline(existing.callerId) || !isOnline(existing.calleeId);
            if (!stale) {
                push(callerId, new CallPushMessage(CallSignalType.BUSY, applicationId, callId, null, null, null));
                return;
            }
            calls.remove(applicationId);
        }
        ActiveCall call = new ActiveCall(callId, callerId, calleeId, clock.instant());
        if (!isOnline(calleeId)) {
            push(callerId, new CallPushMessage(CallSignalType.UNAVAILABLE, applicationId, callId, null, null, null));
            postMissed(applicationId, parties, call);
            return;
        }
        calls.put(applicationId, call);
        push(calleeId, new CallPushMessage(CallSignalType.INVITE, applicationId, callId, callerId,
                nameOf(parties, callerId), null));
    }

    /** Dang co it nhat 1 session STOMP cua tai khoan nay (tuc dang mo app/tab) - cung cach ChatService.isViewingChannel(). */
    private boolean isOnline(UUID accountId) {
        return simpUserRegistry.getUser(accountId.toString()) != null;
    }

    /** Chi ben duoc goi (callee) moi ACCEPT/REJECT. */
    private void requireCallee(ActiveCall call, UUID senderId) {
        if (!senderId.equals(call.calleeId) || call.state != State.RINGING) {
            throw new BusinessException(ErrorCode.CALL_STATE_INVALID);
        }
    }

    /** Chi ben goi (caller) moi CANCEL, va chi khi cuoc goi chua duoc nghe. */
    private void requireCaller(ActiveCall call, UUID senderId) {
        if (!senderId.equals(call.callerId) || call.state != State.RINGING) {
            throw new BusinessException(ErrorCode.CALL_STATE_INVALID);
        }
    }

    /** Ghi SYSTEM message "Cuoc goi nho tu {ten nguoi goi} luc HH:mm" vao kenh chat (neu kenh dang OPEN). */
    private void postMissed(UUID applicationId, TaskApplicationParties parties, ActiveCall call) {
        chatService.postSystemMessageIfOpen(applicationId,
                ChatSystemMessages.callMissed(nameOf(parties, call.callerId), call.startedAt));
    }

    /** Day 1 tin bao hieu toi dung 1 tai khoan qua "/user/queue/call". */
    private void push(UUID accountId, CallPushMessage message) {
        messagingTemplate.convertAndSendToUser(accountId.toString(), "/queue/call", message);
    }

    /** Ten hien thi cua 1 ben trong application. */
    private String nameOf(TaskApplicationParties parties, UUID accountId) {
        return accountId.equals(parties.posterId()) ? parties.posterName() : parties.taskerName();
    }

    /** 403 neu accountId khong phai Poster/Tasker cua application; 404 neu application khong ton tai. */
    private TaskApplicationParties requireParties(UUID applicationId, UUID accountId) {
        TaskApplicationParties parties = taskFacade.getApplicationParties(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (!accountId.equals(parties.posterId()) && !accountId.equals(parties.taskerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_CHANNEL);
        }
        return parties;
    }

    /**
     * Cua so cho phep goi (quyet dinh 2026-11-16): booking ton tai va (da xuat phat MOVING/ARRIVED/WORKING, hoac CONFIRMED
     * va da qua moc mo khoa xuat phat booking_start_moving_lead_minutes truoc gio hen). Tu AWAITING_CONFIRMATION tro di
     * (da bao xong) va truoc moc mo khoa thi khong cho goi.
     */
    private void requireCallWindowOpen(TaskApplicationParties parties) {
        BookingSummary booking = bookingFacade.findByApplicationId(parties.applicationId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CALL_NOT_ALLOWED));
        BookingStatus status = booking.status();
        boolean open = status == BookingStatus.MOVING || status == BookingStatus.ARRIVED || status == BookingStatus.WORKING;
        if (status == BookingStatus.CONFIRMED) {
            Duration lead = Duration.ofMinutes(adminFacade.getBookingStartMovingLeadMinutes());
            open = booking.scheduledAt() == null || !clock.instant().isBefore(booking.scheduledAt().minus(lead));
        }
        if (!open) {
            throw new BusinessException(ErrorCode.CALL_NOT_ALLOWED);
        }
    }
}
