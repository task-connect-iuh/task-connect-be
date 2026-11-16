package vn.taskconnect.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Mot luot xem ho so cong khai (V112): tai khoan viewerAccountId (khac chu ho so) vua mo ho so cong khai cua
 * profileAccountId. Moi dong = 1 luot, khong loai trung. Xem ProfileViewService.
 */
@Entity
@Table(name = "user_profile_views")
public class UserProfileView {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "profile_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID profileAccountId;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "viewer_account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID viewerAccountId;

    @Column(name = "viewed_at", nullable = false, updatable = false)
    private Instant viewedAt;

    protected UserProfileView() {
        // JPA
    }

    public UserProfileView(UUID id, UUID profileAccountId, UUID viewerAccountId, Instant viewedAt) {
        this.id = id;
        this.profileAccountId = profileAccountId;
        this.viewerAccountId = viewerAccountId;
        this.viewedAt = viewedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getProfileAccountId() {
        return profileAccountId;
    }

    public UUID getViewerAccountId() {
        return viewerAccountId;
    }

    public Instant getViewedAt() {
        return viewedAt;
    }
}
