package vn.taskconnect.chat.infrastructure;

import java.security.Principal;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;
import vn.taskconnect.complaint.api.ComplaintFacade;
import vn.taskconnect.security.jwt.AuthenticatedPrincipal;
import vn.taskconnect.security.jwt.JwtTokenProvider;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.dto.TaskApplicationParties;

/**
 * Xac thuc JWT tai buoc CONNECT cua STOMP, va kiem tra quyen tai buoc SUBSCRIBE cho cac topic
 * khoa theo applicationId - tai su dung JwtTokenProvider giong JwtAuthenticationFilter
 * (REST), khong dung co che rieng. Client phai gui access token qua STOMP native header
 * "Authorization: Bearer <token>" trong frame CONNECT (khong dung query param de tranh lo
 * token vao access log). Thieu/sai token, hoac subscribe topic cua application khong phai cua
 * minh: nem MessagingException, Spring gui lai STOMP ERROR frame va dong ket noi/tu choi
 * subscribe - khong co GlobalExceptionHandler kieu REST o day.
 *
 * <p>Tu 2026-10-07 them "/topic/booking/{applicationId}/location" (vi tri Tasker live),
 * "/topic/booking/{applicationId}/status" (thay doi trang thai booking) VA
 * "/topic/booking/{applicationId}/reviews" (danh gia vua doi - module Review, dat chung prefix
 * "booking" de tai su dung dung 1 gate da co, xem ReviewRealtimePublisher) - tat ca them cung
 * ly do: ben khong hanh dong khong phai tai lai trang - ben canh "/topic/chat/{applicationId}"
 * da co - dung chung 1 gate Poster/Tasker cua application qua TaskFacade.getApplicationParties(),
 * vi ca 4 kenh deu khoa theo dung applicationId.
 *
 * <p>Tu 2026-11-06 them "/topic/complaints/{complaintId}" VA "/topic/complaints/{complaintId}/
 * status" (xem ComplaintWebSocketPublisher) - khoa theo complaintId, nguoi duoc subscribe la
 * Poster/Tasker cua CHINH khieu nai do hoac bat ky ai mang vai tro ADMIN (ComplaintFacade.
 * isParticipantOrAdmin()), vi day la kenh chat 3 ben (Poster, Tasker, Admin), khac 4 kenh tren
 * chi 2 ben. Truoc do destination nay khong khop CHAT_TOPIC_PREFIX/BOOKING_TOPIC_PREFIX nao nen
 * khong bi chan - bat ky tai khoan da dang nhap nao cung subscribe duoc khieu nai cua nguoi
 * khac, da vit lai thanh 1 lo hong, gio cham gate nhu cac kenh con lai.
 *
 * <p>Dat chung trong class nay (khong tach rieng theo tung module) vi day la ha tang WebSocket
 * DUY NHAT cua toan he thong, khong phai nghiep vu cua rieng Chat - Chat goi qua TaskFacade
 * (cua module Task) va ComplaintFacade (cua module Complaint) giong nhu moi module khac, khong
 * dung truc tiep entity/repository cua 2 module do.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String CHAT_TOPIC_PREFIX = "/topic/chat/";
    private static final String BOOKING_TOPIC_PREFIX = "/topic/booking/";
    private static final String[] BOOKING_TOPIC_SUFFIXES = { "/location", "/status", "/reviews" };
    private static final String COMPLAINT_TOPIC_PREFIX = "/topic/complaints/";
    private static final String COMPLAINT_STATUS_SUFFIX = "/status";

    private final JwtTokenProvider tokenProvider;
    private final TaskFacade taskFacade;
    private final ComplaintFacade complaintFacade;

    // @Lazy bat buoc: ComplaintFacadeImpl -> BookingFacadeImpl -> BookingRealtimePublisher ->
    // DelegatingWebSocketMessageBrokerConfiguration -> WebSocketConfig -> chinh
    // StompAuthChannelInterceptor nay, tao vong lap neu inject ComplaintFacade truc tiep (eager)
    // - phat hien luc khoi dong context 2026-11-06, cung pattern @Lazy da dung o
    // PaymentFacadeImpl (vi ComplaintFacade cung nam trong vong goi nguoc do).
    public StompAuthChannelInterceptor(JwtTokenProvider tokenProvider, TaskFacade taskFacade,
            @Lazy ComplaintFacade complaintFacade) {
        this.tokenProvider = tokenProvider;
        this.taskFacade = taskFacade;
        this.complaintFacade = complaintFacade;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        // QUAN TRONG: phai dung getAccessor() (lay dung accessor mutable ma StompSubProtocolHandler
        // da tao san khi giai ma frame), khong dung StompHeaderAccessor.wrap(message) - wrap() tao
        // 1 accessor BAN SAO, accessor.setUser() goi tren ban sao khong duoc ghi nguoc lai vao
        // message that su duoc tra ve o cuoi method. Hau qua neu dung wrap(): setUser() luc CONNECT
        // khong co tac dung gi, phien WebSocket khong bao gio gan duoc Principal, moi lan SUBSCRIBE
        // sau do accessor.getUser() luon null -> luon bi tu choi CHT-403-FORBIDDEN_CHANNEL du dung
        // la Poster/Tasker that - phat hien qua smoke test WebSocket thu cong (2026-09-19).
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeSubscribe(accessor);
        }
        return message;
    }

    /** Xac thuc token o frame CONNECT (1 lan/ket noi) - cac frame sau dung lai Principal da gan o day. */
    private void authenticate(StompHeaderAccessor accessor) {
        AuthenticatedPrincipal principal = parseToken(accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION));
        if (principal == null) {
            throw new MessagingException("CHT-401-WS_UNAUTHENTICATED: khong xac thuc duoc ket noi WebSocket");
        }
        accessor.setUser(new StompPrincipal(principal.accountId()));
    }

    /**
     * Chi topic dang "/topic/chat/{applicationId}" hoac "/topic/booking/{applicationId}/..."
     * (location/status/reviews) moi can kiem tra rieng - phai la dung Poster/Tasker cua
     * application do (dac ta muc 11, mo rong 2026-10-07 cho vi tri live + thay doi trang thai +
     * danh gia). Topic khac (vd "/user/.../queue/inbox") da tu gioi han dung 1 tai khoan boi co
     * che convertAndSendToUser cua Spring, khong can kiem tra them o day.
     */
    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        UUID complaintId = extractComplaintId(destination);
        if (complaintId != null) {
            authorizeComplaintSubscribe(accessor, complaintId);
            return;
        }
        UUID applicationId = extractScopedApplicationId(destination);
        if (applicationId == null) {
            return;
        }
        UUID accountId = resolveAccountId(accessor.getUser());
        TaskApplicationParties parties = taskFacade.getApplicationParties(applicationId).orElse(null);
        boolean allowed = accountId != null && parties != null
                && (accountId.equals(parties.posterId()) || accountId.equals(parties.taskerId()));
        if (!allowed) {
            throw new MessagingException("CHT-403-FORBIDDEN_CHANNEL: khong co quyen xem kenh nay");
        }
    }

    /** Rieng cho "/topic/complaints/{id}" va "/topic/complaints/{id}/status" - xem ComplaintFacade.isParticipantOrAdmin(). */
    private void authorizeComplaintSubscribe(StompHeaderAccessor accessor, UUID complaintId) {
        UUID accountId = resolveAccountId(accessor.getUser());
        boolean allowed = accountId != null && complaintFacade.isParticipantOrAdmin(complaintId, accountId);
        if (!allowed) {
            throw new MessagingException("CHT-403-FORBIDDEN_CHANNEL: khong co quyen xem kenh nay");
        }
    }

    /** Tach complaintId tu "/topic/complaints/{uuid}" hoac "/topic/complaints/{uuid}/status" - null neu khong khop. */
    private UUID extractComplaintId(String destination) {
        if (destination == null || !destination.startsWith(COMPLAINT_TOPIC_PREFIX)) {
            return null;
        }
        String rest = destination.substring(COMPLAINT_TOPIC_PREFIX.length());
        String idPart = rest.endsWith(COMPLAINT_STATUS_SUFFIX)
                ? rest.substring(0, rest.length() - COMPLAINT_STATUS_SUFFIX.length()) : rest;
        return parseUuid(idPart);
    }

    /** Bore token khoi header "Bearer <token>" va xac thuc qua JwtTokenProvider - null neu thieu/sai. */
    private AuthenticatedPrincipal parseToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return null;
        }
        return tokenProvider.parse(authorizationHeader.substring("Bearer ".length())).orElse(null);
    }

    /** Lay accountId tu Principal da gan luc CONNECT - null neu vi ly do nao do chua co (khong nen xay ra sau authenticate()). */
    private UUID resolveAccountId(Principal user) {
        return user instanceof StompPrincipal stompPrincipal ? stompPrincipal.accountId() : null;
    }

    /**
     * Tach applicationId tu destination dang "/topic/chat/{uuid}" hoac
     * "/topic/booking/{uuid}/<suffix>" voi suffix la 1 trong BOOKING_TOPIC_SUFFIXES - null neu
     * khong khop dinh dang nao ca.
     */
    private UUID extractScopedApplicationId(String destination) {
        if (destination == null) {
            return null;
        }
        if (destination.startsWith(CHAT_TOPIC_PREFIX)) {
            return parseUuid(destination.substring(CHAT_TOPIC_PREFIX.length()));
        }
        if (destination.startsWith(BOOKING_TOPIC_PREFIX)) {
            for (String suffix : BOOKING_TOPIC_SUFFIXES) {
                if (destination.endsWith(suffix)) {
                    String middle = destination.substring(BOOKING_TOPIC_PREFIX.length(),
                            destination.length() - suffix.length());
                    return parseUuid(middle);
                }
            }
        }
        return null;
    }

    /** Parse an toan 1 UUID tu chuoi - null neu khong dung dinh dang (khong nem exception ra ngoai). */
    private UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
