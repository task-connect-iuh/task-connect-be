package vn.taskconnect.user.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.api.SkillVerificationStatus;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.ServiceCategorySummary;
import vn.taskconnect.user.api.dto.TaskerLocationSummary;
import vn.taskconnect.user.api.dto.TaskerMatchCandidateSummary;
import vn.taskconnect.user.api.dto.UrgentTaskerCandidate;
import vn.taskconnect.user.api.dto.UserProfileSummary;
import vn.taskconnect.user.api.dto.VerifiedIdentitySummary;
import vn.taskconnect.user.api.dto.ViolationOutcome;
import vn.taskconnect.user.entity.TaskerSkillProfile;
import vn.taskconnect.user.entity.UserProfile;
import vn.taskconnect.user.repository.KycVerificationRepository;
import vn.taskconnect.user.repository.ServiceCategoryRepository;
import vn.taskconnect.user.repository.TaskerSkillProfileRepository;
import vn.taskconnect.user.repository.TaskerAvailabilityRepository;
import vn.taskconnect.user.repository.UserProfileRepository;

@Service
class UserFacadeImpl implements UserFacade {

    // Hang so co dinh (quyet dinh nguoi dung 2026-12-09), KHONG phai tham so Admin - cung quy uoc
    // voi cua so 48h cua BookingFacadeImpl.submitRework().
    private static final Duration VIOLATION_RESET_WINDOW = Duration.ofDays(30);
    private static final Duration VIOLATION_SANCTION_DURATION = Duration.ofDays(3);

    private final UserProfileRepository profileRepository;
    private final ServiceCategoryRepository categoryRepository;
    private final TaskerSkillProfileRepository skillProfileRepository;
    private final TaskerAvailabilityRepository availabilityRepository;
    private final KycVerificationRepository kycVerificationRepository;
    private final Clock clock;

    UserFacadeImpl(UserProfileRepository profileRepository, ServiceCategoryRepository categoryRepository,
            TaskerSkillProfileRepository skillProfileRepository, TaskerAvailabilityRepository availabilityRepository,
            KycVerificationRepository kycVerificationRepository, Clock clock) {
        this.profileRepository = profileRepository;
        this.categoryRepository = categoryRepository;
        this.skillProfileRepository = skillProfileRepository;
        this.availabilityRepository = availabilityRepository;
        this.kycVerificationRepository = kycVerificationRepository;
        this.clock = clock;
    }

    /** Doc ho so va anh xa sang UserProfileSummary de tra cho module khac qua UserFacade. */
    @Override
    public Optional<UserProfileSummary> findProfile(UUID accountId) {
        return profileRepository.findByAccountId(accountId)
                .map(profile -> new UserProfileSummary(
                        profile.getAccountId(),
                        profile.getFullName(),
                        profile.getAvatarUrl(),
                        profile.getOperatingArea(),
                        profile.getKycStatus()));
    }

    /** Doc danh muc con hien hanh va anh xa sang ServiceCategorySummary cho module khac. */
    @Override
    public List<ServiceCategorySummary> listActiveServiceCategories() {
        return categoryRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(category -> new ServiceCategorySummary(
                        category.getId(), category.getCode(), category.getName(), category.getDescription(),
                        category.getKeywords(), category.getMinExperienceYears()))
                .toList();
    }

    /**
     * Goi tu Auth ngay sau khi tao tai khoan (xem AuthService.register()) de ho ten nhap o
     * form dang ky hien dung ngay tu lan dang nhap dau, thay vi cho toi khi nguoi dung tu
     * vao trang Ho so bam luu lan dau (lazy-create cu). operatingArea de rong ("") - van
     * thoa NOT NULL cua schema, nguoi dung dien sau. Bo qua neu da co ho so: idempotent,
     * phong truong hop su kien duoc goi lai (vd retry).
     */
    @Override
    @Transactional
    public void createInitialProfile(UUID accountId, String fullName) {
        if (profileRepository.findByAccountId(accountId).isPresent()) {
            return;
        }
        Instant now = clock.instant();
        profileRepository.save(new UserProfile(UUID.randomUUID(), accountId, fullName, "", now));
    }

    /**
     * Doc cong tac accepts_direct_invites tren ho so ky nang dung category - false neu Tasker
     * chua tung khai bao ho so ky nang cho category do (khong co profile de moi vao).
     */
    @Override
    public boolean acceptsDirectInvites(UUID accountId, UUID categoryId) {
        return skillProfileRepository.findByAccountIdAndCategoryId(accountId, categoryId)
                .map(TaskerSkillProfile::isAcceptsDirectInvites)
                .orElse(false);
    }

    /**
     * Goi tu Auth (AuthAccountCleanupService) truoc khi xoa tai khoan UNVERIFIED qua han -
     * xoa truoc ho so gan voi cac accountId nay de tranh loi FK RESTRICT tu
     * fk_user_profiles_account khi Auth xoa chinh tai khoan.
     */
    @Override
    @Transactional
    public int deleteProfilesByAccountIds(Collection<UUID> accountIds) {
        if (accountIds.isEmpty()) {
            return 0;
        }
        return profileRepository.deleteByAccountIdIn(accountIds);
    }

    /**
     * Gop du lieu tu user_tasker_skill_profiles + user_profiles + user_tasker_availability
     * thanh TaskerMatchCandidateSummary cho module Matching. Bo qua Tasker chua co ho so ca
     * nhan (khong the xay ra trong du lieu hop le vi ho so duoc tao ngay luc dang ky, nhung
     * van phong thu de khong NPE neu du lieu demo thieu sot).
     */
    @Override
    public List<TaskerMatchCandidateSummary> findMatchCandidates(UUID categoryId) {
        List<TaskerSkillProfile> skills = skillProfileRepository.findByCategoryId(categoryId);
        List<TaskerMatchCandidateSummary> candidates = new ArrayList<>();
        for (TaskerSkillProfile skill : skills) {
            UserProfile profile = profileRepository.findByAccountId(skill.getAccountId()).orElse(null);
            if (profile == null) {
                continue;
            }
            List<TaskerMatchCandidateSummary.AvailabilitySlot> slots = availabilityRepository
                    .findByAccountIdOrderByDayOfWeekAscStartTimeAsc(skill.getAccountId()).stream()
                    .map(slot -> new TaskerMatchCandidateSummary.AvailabilitySlot(
                            slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime()))
                    .toList();
            candidates.add(new TaskerMatchCandidateSummary(
                    skill.getAccountId(), skill.getCategoryId(), skill.getVerificationStatus(), profile.getKycStatus(),
                    skill.getYearsExperience(), profile.getLocationLat(), profile.getLocationLng(),
                    profile.getPreferredRadiusKm(), profile.getBio(), slots, profile.isAcceptingNewJobs()));
        }
        return candidates;
    }

    /**
     * Tasker du dieu kien "nang luc + cong tac" nhan thong bao viec gap cua 1 nhom dich vu (2026-11-15): co ho so ky nang
     * VERIFIED cho dung category, da KYC VERIFIED (neu chua KYC thi khong ung tuyen duoc nen khong bao), dang bat "Dang
     * nhan viec moi" va "Nhan viec gap". Kem vi tri/ban kinh/lich ranh de Matching loc tiep (xem UrgentTaskerCandidate).
     */
    @Override
    public List<UrgentTaskerCandidate> findUrgentTaskerCandidates(UUID categoryId) {
        List<UrgentTaskerCandidate> candidates = new ArrayList<>();
        for (TaskerSkillProfile skill : skillProfileRepository.findByCategoryId(categoryId)) {
            if (skill.getVerificationStatus() != SkillVerificationStatus.VERIFIED) {
                continue;
            }
            UserProfile profile = profileRepository.findByAccountId(skill.getAccountId()).orElse(null);
            if (profile == null || profile.getKycStatus() != KycStatus.VERIFIED
                    || !profile.isAcceptingNewJobs() || !profile.isAcceptsUrgentJobs()) {
                continue;
            }
            List<TaskerMatchCandidateSummary.AvailabilitySlot> slots = availabilityRepository
                    .findByAccountIdOrderByDayOfWeekAscStartTimeAsc(skill.getAccountId()).stream()
                    .map(slot -> new TaskerMatchCandidateSummary.AvailabilitySlot(
                            slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime()))
                    .toList();
            candidates.add(new UrgentTaskerCandidate(profile.getAccountId(), profile.getLocationLat(),
                    profile.getLocationLng(), profile.getPreferredRadiusKm(), profile.getAvailabilityMode(), slots));
        }
        return candidates;
    }

    /** Doc lan KYC VERIFIED gan nhat va anh xa sang VerifiedIdentitySummary - xem Javadoc UserFacade. */
    @Override
    public Optional<VerifiedIdentitySummary> findVerifiedIdentity(UUID accountId) {
        return kycVerificationRepository.findFirstByAccountIdAndStatusOrderBySubmittedAtDesc(accountId,
                KycStatus.VERIFIED).map(kyc -> new VerifiedIdentitySummary(accountId, kyc.getFullNameOnId()));
    }

    /**
     * Doc toa do vi tri da khai bao cua Tasker. Rong neu chua co ho so, hoac co ho so nhung
     * location_lat/location_lng con null (tai khoan cu chua tung khai bao toa do).
     */
    @Override
    public Optional<TaskerLocationSummary> findOwnLocation(UUID accountId) {
        return profileRepository.findByAccountId(accountId)
                .filter(profile -> profile.getLocationLat() != null && profile.getLocationLng() != null)
                .map(profile -> new TaskerLocationSummary(profile.getLocationLat(), profile.getLocationLng()));
    }

    /** Con hieu luc khi co ho so VA sanctionedUntil dang sau thoi diem hien tai - xem Javadoc UserFacade. */
    @Override
    public boolean isSanctioned(UUID accountId) {
        return profileRepository.findByAccountId(accountId)
                .map(UserProfile::getSanctionedUntil)
                .map(until -> until.isAfter(clock.instant()))
                .orElse(false);
    }

    /** Ghi thang sanctionedUntil - xem Javadoc UserFacade. Khong lam gi neu chua co ho so (bat bien he thong). */
    @Override
    @Transactional
    public void sanctionUntil(UUID accountId, Instant until) {
        profileRepository.findByAccountId(accountId)
                .ifPresent(profile -> profile.sanctionUntil(until, clock.instant()));
    }

    /** Ghi nhan vi pham va tra ve ket qua che tai - xem Javadoc UserFacade. Khong lam gi neu chua co ho so (bat bien he thong). */
    @Override
    @Transactional
    public ViolationOutcome recordViolation(UUID accountId, Instant now) {
        return profileRepository.findByAccountId(accountId)
                .map(profile -> {
                    boolean sanctioned = profile.recordViolation(now, VIOLATION_RESET_WINDOW, VIOLATION_SANCTION_DURATION);
                    return new ViolationOutcome(sanctioned, profile.getSanctionedUntil());
                })
                .orElse(new ViolationOutcome(false, null));
    }
}
