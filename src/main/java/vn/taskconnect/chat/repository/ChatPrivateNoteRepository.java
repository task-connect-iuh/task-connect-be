package vn.taskconnect.chat.repository;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.chat.entity.ChatPrivateNote;

/**
 * Truy xuat du lieu bang chat_private_notes. Chi module Chat duoc inject truc tiep repository nay -
 * module khac phai goi qua ChatFacade (hien chua co nhu cau, ghi chu chi phuc vu chinh chu).
 */
public interface ChatPrivateNoteRepository extends JpaRepository<ChatPrivateNote, UUID> {

    /** Ghi chu cua 1 tai khoan cho 1 hoi thoai - UNIQUE (application_id, account_id), toi da 1 ket qua. */
    Optional<ChatPrivateNote> findByApplicationIdAndAccountId(UUID applicationId, UUID accountId);

    /** Xoa ghi chu cua 1 tai khoan cho 1 hoi thoai (nguoi dung xoa het noi dung) - no-op neu chua co. */
    @Transactional
    void deleteByApplicationIdAndAccountId(UUID applicationId, UUID accountId);

    /**
     * Upsert nguyen tu noi dung ghi chu trong 1 cau lenh - FE tu luu sau moi lan ngung go nen 2 request
     * co the toi gan nhau luc dong chua ton tai; cau nay khong bao gio vi pham UNIQUE (application_id,
     * account_id). Cung ly do va cung cach bind byte[16] voi TaskPosterViewStateRepository.upsertViewedAt().
     */
    @Transactional
    @Modifying
    @Query(value = "INSERT INTO chat_private_notes (id, application_id, account_id, content, updated_at) "
            + "VALUES (:id, :applicationId, :accountId, :content, :updatedAt) "
            + "ON DUPLICATE KEY UPDATE content = VALUES(content), updated_at = VALUES(updated_at)", nativeQuery = true)
    void upsertContent(@Param("id") byte[] id, @Param("applicationId") byte[] applicationId,
            @Param("accountId") byte[] accountId, @Param("content") String content, @Param("updatedAt") Instant updatedAt);

    /** Tien ich cho upsertContent() nhan UUID thay vi byte[] - goi tu ChatPrivateNoteService. */
    default void upsertContent(UUID id, UUID applicationId, UUID accountId, String content, Instant updatedAt) {
        upsertContent(toBytes(id), toBytes(applicationId), toBytes(accountId), content, updatedAt);
    }

    /** UUID -> 16 byte big-endian (msb roi lsb), trung dang Hibernate ghi cot BINARY(16). */
    private static byte[] toBytes(UUID uuid) {
        return ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits()).putLong(uuid.getLeastSignificantBits())
                .array();
    }
}
