package vn.taskconnect.chat.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.taskconnect.chat.entity.ChatChannelReadState;

/**
 * Truy xuat du lieu bang chat_channel_read_states. Chi module Chat duoc inject truc tiep
 * repository nay - module khac phai goi qua ChatFacade.
 */
public interface ChatChannelReadStateRepository extends JpaRepository<ChatChannelReadState, UUID> {

    /** Moc da doc cua 1 tai khoan trong 1 kenh - UNIQUE (channel_id, account_id), toi da 1 ket qua. */
    Optional<ChatChannelReadState> findByChannelIdAndAccountId(UUID channelId, UUID accountId);
}
