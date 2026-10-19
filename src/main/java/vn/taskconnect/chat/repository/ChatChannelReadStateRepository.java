package vn.taskconnect.chat.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.chat.entity.ChatChannelReadState;

/**
 * Truy xuat du lieu bang chat_channel_read_states. Chi module Chat duoc inject truc tiep
 * repository nay - module khac phai goi qua ChatFacade.
 */
public interface ChatChannelReadStateRepository extends JpaRepository<ChatChannelReadState, UUID> {

    /** Moc da doc cua 1 tai khoan trong 1 kenh - UNIQUE (channel_id, account_id), toi da 1 ket qua. */
    Optional<ChatChannelReadState> findByChannelIdAndAccountId(UUID channelId, UUID accountId);

    /**
     * Dung rieng cho ChatService.markChannelRead(): khoa PESSIMISTIC_WRITE ngay luc doc (sua
     * 2026-10-16) - khoa ChatChannel truoc do (findByIdForUpdate) khong du vi REPEATABLE READ cua
     * MySQL/MariaDB chot snapshot doc nhat quan tu lan SELECT khong-khoa DAU TIEN trong transaction
     * (requireParties() goi truoc do), nen 1 SELECT thuong o day van co the khong thay dong vua
     * duoc transaction khac insert+commit trong luc request nay dang cho khoa ChatChannel, dan toi
     * INSERT trung unique constraint uq_chat_channel_read_states_channel_account. Locking read thi
     * luon doc ban moi nhat da commit, bo qua snapshot cu. Khong dung cho cac thao tac khac.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ChatChannelReadState s where s.channelId = :channelId and s.accountId = :accountId")
    Optional<ChatChannelReadState> findByChannelIdAndAccountIdForUpdate(@Param("channelId") UUID channelId,
            @Param("accountId") UUID accountId);
}
