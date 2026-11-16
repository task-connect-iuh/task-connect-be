package vn.taskconnect.chat.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.chat.api.ChatMessageType;
import vn.taskconnect.chat.api.ProposalStatus;
import vn.taskconnect.chat.entity.ChatMessage;

/**
 * Truy xuat du lieu bang chat_messages. Chi module Chat duoc inject truc tiep repository nay -
 * module khac phai goi qua ChatFacade.
 */
public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    /** Toan bo tin nhan cua 1 kenh, sap theo thoi gian gui - dung cho man lich su chat. */
    List<ChatMessage> findByChannelIdOrderByCreatedAtAsc(UUID channelId);

    /**
     * Tin nhan gan nhat cua 1 kenh MA accountId duoc phep thay (tin chung hoac tin dinh huong rieng cho
     * accountId) - dung de hien preview/thoi gian trong Inbox, de tin chi danh cho ben kia khong lo ra o
     * preview. Truyen PageRequest.of(0, 1) de lay dung 1 dong.
     */
    @Query("select m from ChatMessage m where m.channelId = :channelId "
            + "and (m.visibleToAccountId is null or m.visibleToAccountId = :accountId) "
            + "order by m.createdAt desc")
    List<ChatMessage> findLatestVisibleTo(@Param("channelId") UUID channelId, @Param("accountId") UUID accountId,
            Pageable pageable);

    /** Co de xuat dung loai dang PROPOSED trong kenh khong - dung cho ChatFacade.hasPendingProposal(), bat ke ai tao. */
    boolean existsByChannelIdAndMessageTypeAndProposalStatus(UUID channelId, ChatMessageType messageType,
            ProposalStatus proposalStatus);

    /**
     * Chinh tin nhan de xuat dung loai dang PROPOSED trong kenh (neu co) - dung cho
     * ChatService.findPendingRescheduleProposal() de FE khoi tao card thong bao o man chi tiet
     * viec. An toan vi hasPendingProposal() da khoa "1 de xuat treo" truoc khi tao moi, nen toi da
     * 1 dong PROPOSED cho moi (channelId, messageType).
     */
    Optional<ChatMessage> findByChannelIdAndMessageTypeAndProposalStatus(UUID channelId, ChatMessageType messageType,
            ProposalStatus proposalStatus);

    /**
     * Cac tin nhan de xuat dung loai dang PROPOSED trong 1 tap kenh - dung cho
     * ChatFacade.findPendingRescheduleProposals() (1 query cho ca danh sach "Viec cua toi").
     */
    List<ChatMessage> findByChannelIdInAndMessageTypeAndProposalStatus(Collection<UUID> channelIds,
            ChatMessageType messageType, ProposalStatus proposalStatus);

    /** Moi tin nhan de xuat dung loai dang PROPOSED (moi kenh toi da 1) - dung cho job quet de xuat doi lich het han. */
    List<ChatMessage> findByMessageTypeAndProposalStatus(ChatMessageType messageType, ProposalStatus proposalStatus);

    /**
     * Co de xuat dung loai dang PROPOSED trong kenh, tao boi nguoi KHAC accountId khong - dung
     * de tinh "Can phan hoi" trong Inbox (de xuat cua chinh minh khong tinh la can minh phan hoi).
     */
    boolean existsByChannelIdAndMessageTypeAndProposalStatusAndSenderAccountIdNot(UUID channelId,
            ChatMessageType messageType, ProposalStatus proposalStatus, UUID senderAccountId);

    /**
     * Tin nhan de xuat (PRICE_PROPOSAL) ung voi 1 tap task_price_history id - dung cho
     * ChatFacade.findProposalStatusesByPriceHistoryIds() (man "Lich su gia" o module Task).
     */
    List<ChatMessage> findByRefPriceHistoryIdIn(Collection<UUID> refPriceHistoryIds);

    /**
     * Dem so tin nhan "chua doc" cua 1 kenh doi voi 1 tai khoan - created_at sau moc after, VA
     * do ben kia gui (khong phai chinh accountId). Tin SYSTEM (senderAccountId luon null) KHONG
     * tinh: JPQL "<>" so voi NULL la UNKNOWN nen tu loai SYSTEM ra - day la chu y (doi quyet dinh
     * 2026-10-04 theo yeu cau nguoi dung 2026-10-28), cac su kien he thong da co chuong thong bao
     * lo (xem NotificationType), badge chat chi con danh cho tin nhan that cua nguoi dung.
     */
    @Query("select count(m) from ChatMessage m where m.channelId = :channelId and m.createdAt > :after "
            + "and m.senderAccountId <> :accountId")
    long countUnread(@Param("channelId") UUID channelId, @Param("after") Instant after,
            @Param("accountId") UUID accountId);
}
