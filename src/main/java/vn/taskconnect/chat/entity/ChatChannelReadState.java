package vn.taskconnect.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Moc "da doc toi dau" cua 1 tai khoan trong 1 kenh chat - 1 dong/(channelId, accountId), dung
 * de tinh so tin nhan chua doc hien o Inbox (badge do, quyet dinh nguoi dung 2026-10-04). Upsert
 * (tao moi hoac cap nhat lastReadAt) moi lan FE mark-as-read, xem ChatService.markChannelRead().
 */
@Entity
@Table(name = "chat_channel_read_states")
public class ChatChannelReadState {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "channel_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID channelId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "last_read_at", nullable = false)
    private Instant lastReadAt;

    protected ChatChannelReadState() {
        // JPA
    }

    /** Tao dong moc da doc moi cho 1 cap (channel, account) - goi lan dau tien account nay mark-as-read kenh nay. */
    public static ChatChannelReadState of(UUID id, UUID channelId, UUID accountId, Instant now) {
        ChatChannelReadState state = new ChatChannelReadState();
        state.id = id;
        state.channelId = channelId;
        state.accountId = accountId;
        state.lastReadAt = now;
        return state;
    }

    /** Doi moc da doc sang thoi diem moi (mark-as-read lai, tin nhan truoc moc nay het tinh la chua doc). */
    public void markReadAt(Instant now) {
        this.lastReadAt = now;
    }

    /** Id noi bo cua dong moc nay. */
    public UUID getId() {
        return id;
    }

    /** Id kenh chat ung voi moc nay. */
    public UUID getChannelId() {
        return channelId;
    }

    /** Id tai khoan so huu moc nay. */
    public UUID getAccountId() {
        return accountId;
    }

    /** Thoi diem da doc toi dau. */
    public Instant getLastReadAt() {
        return lastReadAt;
    }
}
