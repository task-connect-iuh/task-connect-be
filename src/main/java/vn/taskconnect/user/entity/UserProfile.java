package vn.taskconnect.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.taskconnect.user.api.AvailabilityMode;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.api.LocationType;

/**
 * Ho so ca nhan cua mot tai khoan. Xem V2__create_user_tables.sql. Diem uy tin KHONG
 * luu o day (doc tu review.reputation_scores khi module Review ton tai), dung nhu comment
 * cua migration da ghi ro.
 */
@Entity
@Table(name = "user_profiles")
public class UserProfile {

    @Id
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "account_id", columnDefinition = "BINARY(16)", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "address_text", length = 500)
    private String addressText;

    @Column(name = "bio", length = 1000)
    private String bio;

    @Column(name = "operating_area", nullable = false)
    private String operatingArea;

    @Column(name = "location_lat", precision = 10, scale = 7)
    private BigDecimal locationLat;

    @Column(name = "location_lng", precision = 10, scale = 7)
    private BigDecimal locationLng;

    // Ban kinh lam viec uu tien (km) Tasker tu khai bao quanh khu vuc hoat dong - null neu
    // chua khai bao, xem V17__add_preferred_radius_to_user_profiles.sql.
    @Column(name = "preferred_radius_km")
    private Integer preferredRadiusKm;

    // Loai dia diem noi cong viec dien ra, Task Poster tu khai bao - null neu chua khai
    // bao hoac tai khoan dang dung o vai tro Tasker. Xem
    // V22__add_poster_fields_to_user_profiles.sql.
    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", length = 20)
    private LocationType locationType;

    // Luu y cho Tasker khi toi nha Poster (vd "co bao ve, dang ky ten o sanh") - null neu
    // chua khai bao. Xem V22__add_poster_fields_to_user_profiles.sql.
    @Column(name = "arrival_notes", length = 500)
    private String arrivalNotes;

    // Che do lich lam viec Tasker tu khai: FLEXIBLE (gio linh hoat) hoac CUSTOM (tu chon
    // khung gio, xem TaskerAvailability) - null neu chua khai bao (tai khoan cu). Xem
    // V43__add_availability_mode_to_user_profiles.sql.
    @Enumerated(EnumType.STRING)
    @Column(name = "availability_mode", length = 20)
    private AvailabilityMode availabilityMode;

    // Trang thai nhan viec cua Tasker (2026-11-15, V115): acceptingNewJobs = "Dang nhan viec moi" (mac dinh true, tat
    // thi khong xuat hien trong goi y Tasker cho Poster va khong nhan thong bao viec gap); acceptsUrgentJobs = "Nhan
    // viec gap" (mac dinh false, chi bat duoc khi acceptingNewJobs = true - CHECK o DB va kiem tra o service).
    @Column(name = "accepting_new_jobs", nullable = false)
    private boolean acceptingNewJobs = true;

    @Column(name = "accepts_urgent_jobs", nullable = false)
    private boolean acceptsUrgentJobs;

    @Enumerated(EnumType.STRING)
    @Column(name = "kyc_status", nullable = false, length = 20)
    private KycStatus kycStatus;

    // Khoa nhan viec moi den thoi diem nay - Admin set qua ComplaintFacade.giveVerdict() khi
    // co sanctionDays, HOAC he thong tu dong set qua recordViolation() (V152), null neu khong
    // dang bi che tai. Xem V102__add_sanctioned_until_to_user_profiles.sql.
    @Column(name = "sanctioned_until")
    private Instant sanctionedUntil;

    // So lan Tasker vi pham (khong den gio hen / tu huy giua chung booking, cung tinh 1 loai -
    // quyet dinh nguoi dung) ke tu lan reset gan nhat - V152, 2026-12-17. Reset ve 0 (coi nhu
    // chua tung vi pham) khi lastViolationAt da qua 1 thang, xem recordViolation().
    @Column(name = "violation_count", nullable = false)
    private int violationCount;

    // Thoi diem vi pham gan nhat (V152), null neu chua tung vi pham - dung tinh "da qua 1 thang
    // chua" o recordViolation().
    @Column(name = "last_violation_at")
    private Instant lastViolationAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserProfile() {
        // JPA
    }

    /**
     * Tao khung ho so moi voi cac truong bat buoc toi thieu, luon bat dau o kycStatus
     * NOT_SUBMITTED nhu default cua cot trong V2. Goi updateDetails() ngay sau do de dien
     * cac truong con lai - khong lap lai fullName/operatingArea o day de tranh gan hai lan.
     */
    public UserProfile(UUID id, UUID accountId, String fullName, String operatingArea, Instant now) {
        this.id = id;
        this.accountId = accountId;
        this.fullName = fullName;
        this.operatingArea = operatingArea;
        this.kycStatus = KycStatus.NOT_SUBMITTED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Cap nhat cac truong ho so co the sua duoc tu API PATCH /users/me. locationLat/Lng
     * co the null neu nguoi dung khong khai bao toa do.
     */
    public void updateDetails(String fullName, String avatarUrl, String addressText, String bio,
            String operatingArea, BigDecimal locationLat, BigDecimal locationLng, Integer preferredRadiusKm,
            LocationType locationType, String arrivalNotes, AvailabilityMode availabilityMode, Instant now) {
        this.fullName = fullName;
        this.avatarUrl = avatarUrl;
        this.addressText = addressText;
        this.bio = bio;
        this.operatingArea = operatingArea;
        this.locationLat = locationLat;
        this.locationLng = locationLng;
        this.preferredRadiusKm = preferredRadiusKm;
        this.locationType = locationType;
        this.arrivalNotes = arrivalNotes;
        this.availabilityMode = availabilityMode;
        this.updatedAt = now;
    }

    /**
     * Ghi de trang thai nhan viec cua Tasker (2026-11-15). Rang buoc "chi bat Nhan viec gap khi Dang nhan viec moi"
     * kiem tra o UserProfileService.updateWorkStatus, entity khong validate lai (cung convention voi cac entity khac).
     */
    public void updateWorkStatus(boolean acceptingNewJobs, boolean acceptsUrgentJobs, Instant now) {
        this.acceptingNewJobs = acceptingNewJobs;
        this.acceptsUrgentJobs = acceptsUrgentJobs;
        this.updatedAt = now;
    }

    /**
     * Dong bo trang thai KYC sau khi module KYC (Buoc 4) duyet hoac tu choi ho so.
     */
    public void changeKycStatus(KycStatus kycStatus, Instant now) {
        this.kycStatus = kycStatus;
        this.updatedAt = now;
    }

    /** Id noi bo cua ban ghi ho so, khac voi accountId (khoa ngoai sang auth_accounts). */
    public UUID getId() {
        return id;
    }

    /** Id tai khoan so huu ho so nay, unique trong user_profiles. */
    public UUID getAccountId() {
        return accountId;
    }

    /** Ho ten hien thi, bat buoc phai co gia tri (NOT NULL trong schema). */
    public String getFullName() {
        return fullName;
    }

    /** URL anh dai dien, null neu chua tung tai len. */
    public String getAvatarUrl() {
        return avatarUrl;
    }

    /** Dia chi day du dang van ban tu do, null neu chua khai bao. */
    public String getAddressText() {
        return addressText;
    }

    /** Gioi thieu ban than dang van ban tu do, cong khai cho nguoi khac xem - null neu chua khai bao. */
    public String getBio() {
        return bio;
    }

    /** Khu vuc hoat dong, bat buoc phai co gia tri (NOT NULL trong schema). */
    public String getOperatingArea() {
        return operatingArea;
    }

    /** Vi do toa do hoat dong, null neu nguoi dung khong khai bao toa do. */
    public BigDecimal getLocationLat() {
        return locationLat;
    }

    /** Kinh do toa do hoat dong, null neu nguoi dung khong khai bao toa do. */
    public BigDecimal getLocationLng() {
        return locationLng;
    }

    /** Ban kinh lam viec uu tien (km) Tasker tu khai bao, null neu chua khai bao. */
    public Integer getPreferredRadiusKm() {
        return preferredRadiusKm;
    }

    /** Loai dia diem noi cong viec dien ra Poster tu khai, null neu chua khai bao. */
    public LocationType getLocationType() {
        return locationType;
    }

    /** Luu y cho Tasker khi toi nha Poster, null neu chua khai bao. */
    public String getArrivalNotes() {
        return arrivalNotes;
    }

    /** Che do lich lam viec Tasker tu khai (FLEXIBLE/CUSTOM), null neu chua khai bao. */
    public AvailabilityMode getAvailabilityMode() {
        return availabilityMode;
    }

    /** "Dang nhan viec moi" - false thi Tasker khong xuat hien trong goi y Tasker cho Poster va khong nhan thong bao viec gap. */
    public boolean isAcceptingNewJobs() {
        return acceptingNewJobs;
    }

    /** "Nhan viec gap" - true thi Tasker nhan thong bao viec gap phu hop nang luc (chi bat duoc khi acceptingNewJobs). */
    public boolean isAcceptsUrgentJobs() {
        return acceptsUrgentJobs;
    }

    /** Trang thai KYC hien tai, dong bo tu module KYC (Buoc 4) khi duoc duyet/tu choi. */
    public KycStatus getKycStatus() {
        return kycStatus;
    }

    /** Khoa nhan viec moi den thoi diem nay, null neu khong bi che tai - xem ComplaintFacade.giveVerdict(). */
    public void sanctionUntil(Instant until, Instant now) {
        this.sanctionedUntil = until;
        this.updatedAt = now;
    }

    /** Thoi diem het che tai nhan viec, null neu khong dang bi khoa. */
    public Instant getSanctionedUntil() {
        return sanctionedUntil;
    }

    /**
     * Ghi nhan 1 vi pham (khong den gio hen / tu huy giua chung booking - cung tinh 1 loai, quyet
     * dinh nguoi dung, V152, 2026-12-17) va tra ve co bi khoa lan nay khong. Bo dem ve 1 (coi nhu
     * lan dau) neu lastViolationAt null HOAC da qua resetWindow ke tu lan do; nguoc lai (vi pham
     * thu 2 tro di TRONG resetWindow) tang dem va khoa sanctionDuration ke tu bay gio -
     * sanctionedUntil lay MOC XA HON giua gia tri hien tai va (now + sanctionDuration), KHONG BAO
     * GIO rut ngan 1 che tai dang dai hon da ap (vd Admin phan xu khieu nai qua sanctionUntil()).
     * Vi pham dau tien (count == 1) CHI canh bao, khong khoa - khong escalation theo so lan tiep
     * theo trong cung resetWindow (luon dung sanctionDuration, khong tang them).
     */
    public boolean recordViolation(Instant now, Duration resetWindow, Duration sanctionDuration) {
        if (lastViolationAt == null || lastViolationAt.isBefore(now.minus(resetWindow))) {
            this.violationCount = 1;
        } else {
            this.violationCount++;
        }
        this.lastViolationAt = now;
        this.updatedAt = now;
        boolean sanctioned = violationCount >= 2;
        if (sanctioned) {
            Instant candidate = now.plus(sanctionDuration);
            if (sanctionedUntil == null || candidate.isAfter(sanctionedUntil)) {
                this.sanctionedUntil = candidate;
            }
        }
        return sanctioned;
    }

    /** So lan vi pham ke tu lan reset gan nhat (xem recordViolation()). */
    public int getViolationCount() {
        return violationCount;
    }

    /** Thoi diem vi pham gan nhat, null neu chua tung vi pham. */
    public Instant getLastViolationAt() {
        return lastViolationAt;
    }

    /** Thoi diem tao ho so lan dau, khong doi sau do. */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Thoi diem cap nhat gan nhat. */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
