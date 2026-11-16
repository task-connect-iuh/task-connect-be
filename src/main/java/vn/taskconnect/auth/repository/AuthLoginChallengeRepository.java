package vn.taskconnect.auth.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.taskconnect.auth.entity.AuthLoginChallenge;

/** Thu thach dang nhap buoc 2 (OTP email) - xem AuthLoginChallenge. */
public interface AuthLoginChallengeRepository extends JpaRepository<AuthLoginChallenge, UUID> {

    /**
     * Khoa dong luc doc (SELECT ... FOR UPDATE) - 2 request xac minh cung 1 thu thach toi gan nhu dong thoi khong
     * duoc cung doc "chua dung" roi cung cap token, cung ly do findByTokenHashForUpdate cua refresh token.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AuthLoginChallenge c where c.challengeHash = :challengeHash")
    Optional<AuthLoginChallenge> findByChallengeHashForUpdate(@Param("challengeHash") String challengeHash);

    /** Don dep dinh ky cac thu thach da het han - xem AuthTokenCleanupService. */
    @Modifying
    @Query("delete from AuthLoginChallenge c where c.expiresAt < :cutoff")
    int deleteByExpiresAtBefore(@Param("cutoff") Instant cutoff);
}
