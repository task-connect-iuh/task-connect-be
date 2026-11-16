package vn.taskconnect.user.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.common.crypto.AesEncryptionService;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.common.storage.S3PresignedUploadService;
import vn.taskconnect.user.api.CertificationStatus;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.api.SkillVerificationStatus;
import vn.taskconnect.user.api.event.CertificationApprovedEvent;
import vn.taskconnect.user.api.event.CertificationRejectedEvent;
import vn.taskconnect.user.dto.request.RejectCertificationRequest;
import vn.taskconnect.user.dto.request.SubmitSkillRequest;
import vn.taskconnect.user.dto.request.UpdateAcceptsDirectInvitesRequest;
import vn.taskconnect.user.dto.response.CertificationReviewResponse;
import vn.taskconnect.user.dto.response.CertificationReviewSummaryResponse;
import vn.taskconnect.user.dto.response.TaskerSkillResponse;
import vn.taskconnect.user.entity.CategoryCertificateRequirement;
import vn.taskconnect.user.entity.KycVerification;
import vn.taskconnect.user.entity.ServiceCategory;
import vn.taskconnect.user.entity.TaskerCertification;
import vn.taskconnect.user.entity.TaskerSkillProfile;
import vn.taskconnect.user.entity.UserProfile;
import vn.taskconnect.user.repository.CategoryCertificateRequirementRepository;
import vn.taskconnect.user.repository.KycVerificationRepository;
import vn.taskconnect.user.repository.ServiceCategoryRepository;
import vn.taskconnect.user.repository.TaskerCertificationRepository;
import vn.taskconnect.user.repository.TaskerSkillProfileRepository;
import vn.taskconnect.user.repository.UserProfileRepository;

/**
 * Nghiep vu dang ky ky nang Tasker gop nop chung chi (Buoc 6) - mot giao dien, mot lan
 * submit cho moi category: kinh nghiem, gia, va chung chi cung luc. Hai gate KYC (Buoc 4)
 * tach rieng theo hai muc do, khong con doi hoi KYC VERIFIED ngay luc nop nhu ban dau:
 * - submitSkill(): chi doi hoi tai khoan DA TUNG NOP KYC it nhat 1 lan (bat ky trang thai
 *   nao - VERIFYING/VERIFIED/REJECTED deu duoc, xem requireKycSubmitted) - dieu huong Tasker
 *   lam KYC truoc nhung khong bat cho duyet xong moi duoc nop tiep chung chi.
 * - approve(): doi hoi KYC dang VERIFIED (xem requireKycVerified) - vi chi luc Admin thuc su
 *   cong nhan chung chi, danh tinh nguoi nop moi bat buoc phai da xac minh xong.
 * Quyet dinh o docs/PROGRESS-USER-MODULE.md. Quan he OR trong tung category (xem
 * V5__seed_user_certificate_types.sql): chi can MOT chung chi hop le duoc Admin duyet la ho
 * so ky nang cua category do chuyen VERIFIED - khong phai duyet het tat ca chung chi liet ke
 * cho category.
 */
@Service
public class TaskerSkillService {

    /** URL xem file chung chi chi ngan han, sinh moi lan Admin mo chi tiet, khong luu lai. */
    private static final Duration VIEW_URL_TTL = Duration.ofMinutes(10);

    private final TaskerSkillProfileRepository skillRepository;
    private final TaskerCertificationRepository certificationRepository;
    private final CategoryCertificateRequirementRepository requirementRepository;
    private final ServiceCategoryRepository categoryRepository;
    private final KycVerificationRepository kycRepository;
    private final UserProfileRepository profileRepository;
    private final AesEncryptionService encryptionService;
    private final S3PresignedUploadService s3Service;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public TaskerSkillService(TaskerSkillProfileRepository skillRepository,
            TaskerCertificationRepository certificationRepository,
            CategoryCertificateRequirementRepository requirementRepository,
            ServiceCategoryRepository categoryRepository, KycVerificationRepository kycRepository,
            UserProfileRepository profileRepository, AesEncryptionService encryptionService,
            S3PresignedUploadService s3Service, ApplicationEventPublisher eventPublisher, Clock clock) {
        this.skillRepository = skillRepository;
        this.certificationRepository = certificationRepository;
        this.requirementRepository = requirementRepository;
        this.categoryRepository = categoryRepository;
        this.kycRepository = kycRepository;
        this.profileRepository = profileRepository;
        this.encryptionService = encryptionService;
        this.s3Service = s3Service;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Dang ky (hoac nop lai sau khi bi tu choi) ky nang cho mot category, kem nop chung chi
     * cung luc. Ho so ky nang la UPDATE-in-place khi nop lai (UNIQUE account_id+category_id
     * trong V2), con chung chi luon la mot dong moi (giu lich su cac lan bi tu choi).
     */
    @Transactional
    public TaskerSkillResponse submitSkill(UUID accountId, SubmitSkillRequest request) {
        requireCategoryExists(request.categoryId());
        requireKycSubmitted(accountId);
        requireValidCertificateType(request.categoryId(), request.certificateTypeId());
        requireDateOrder(request.issuedDate(), request.expiryDate());
        requirePriceRange(request.priceMin(), request.priceMax());
        requireOwnCertificatePrefix(accountId, request.categoryId(), request.fileKey());

        Instant now = clock.instant();
        TaskerSkillProfile profile = skillRepository.findByAccountIdAndCategoryId(accountId, request.categoryId())
                .orElse(null);
        if (profile == null) {
            profile = new TaskerSkillProfile(UUID.randomUUID(), accountId, request.categoryId(),
                    request.yearsExperience(), request.priceMin(), request.priceMax(), now);
        } else if (profile.getVerificationStatus() == SkillVerificationStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.SKILL_ALREADY_VERIFIED);
        } else if (profile.getVerificationStatus() == SkillVerificationStatus.PENDING) {
            throw new BusinessException(ErrorCode.SKILL_PENDING_REVIEW);
        } else {
            profile.resubmit(request.yearsExperience(), request.priceMin(), request.priceMax(), now);
        }
        profile = skillRepository.save(profile);

        TaskerCertification certification = new TaskerCertification(
                UUID.randomUUID(), accountId, request.categoryId(), request.certificateTypeId(),
                request.certificateNumber() != null ? encryptionService.encrypt(request.certificateNumber()) : null,
                request.issuingAuthority(), request.issuedDate(), request.expiryDate(),
                encryptionService.encrypt(request.fileKey()), request.experienceProofUrl(),
                request.claimedExperienceYears(), now);
        certification = certificationRepository.save(certification);

        return toResponse(profile, certification);
    }

    /**
     * Bat/tat cong tac nhan loi moi truc tiep (INVITED, UC09, Round B5) cho mot category - ho
     * so ky nang cho category do phai da ton tai (SKILL_NOT_FOUND neu chua khai bao ky nang
     * nao cho category nay, khong tao moi ngam).
     */
    @Transactional
    public TaskerSkillResponse updateAcceptsDirectInvites(UUID accountId, UUID categoryId,
            UpdateAcceptsDirectInvitesRequest request) {
        TaskerSkillProfile profile = requireSkillProfile(accountId, categoryId);
        profile.setAcceptsDirectInvites(request.acceptsDirectInvites(), clock.instant());
        return toResponse(profile, latestCertificationOrNull(accountId, categoryId));
    }

    /** Danh sach moi category chinh chu tai khoan da khai bao, kem trang thai chung chi gan nhat. */
    @Transactional(readOnly = true)
    public List<TaskerSkillResponse> getMySkills(UUID accountId) {
        return skillRepository.findByAccountIdOrderByCreatedAtAsc(accountId).stream()
                .map(profile -> toResponse(profile, latestCertificationOrNull(accountId, profile.getCategoryId())))
                .toList();
    }

    /**
     * Toan bo lich su nop chung chi cua mot cap Tasker+category, kem giai ma so hieu chung
     * chi va presigned GET URL ngan han de xem file. Dung chung cho hai noi goi: Admin xet
     * duyet (accountId lay tu path, method public rieng ben Controller) va chinh chu Tasker
     * tu xem lai qua nut "Xem chi tiet" (accountId lay tu principal dang dang nhap) - vi
     * cung mot format DTO va cung logic giai ma/ky URL, khong tach rieng de tranh trung lap.
     */
    @Transactional(readOnly = true)
    public List<CertificationReviewResponse> getCertificationsForReview(UUID accountId, UUID categoryId) {
        return certificationRepository.findByAccountIdAndCategoryIdOrderBySubmittedAtDesc(accountId, categoryId)
                .stream()
                .map(this::toReviewResponse)
                .toList();
    }

    /**
     * Chi danh cho Admin: hang doi cac lan nop chung chi theo status (mac dinh
     * PENDING_REVIEW), xuyen suot moi tai khoan/category, moi nhat truoc. Tra ve DTO nhe
     * (khong giai ma so hieu chung chi, khong ky presigned URL) - xem chi tiet that su goi
     * getCertificationsForReview(accountId, categoryId) rieng.
     *
     * <p>Enrich them ten that/avatar tu user_profiles, ten nhom dich vu tu
     * user_service_categories, va trang thai KYC gan nhat cua tai khoan tu
     * user_kyc_verifications (badge "Da xac thuc KYC" o FE, xem
     * CertificationReviewSummaryResponse) - FE truoc gio hien thang accountId/categoryId dang
     * UUID tho o cot "Tai khoan"/"Nhom dich vu", khong dung lam nghia cho nguoi xet duyet, va
     * Admin phai bam "Xem" tung dong moi biet truoc duoc/khong duoc duyet vi thieu KYC. Tim
     * theo lo (findByAccountIdIn/findAllById/findLatestByAccountIdIn) thay vi goi lai
     * repository trong vong lap, tranh N+1 tren mot trang co the toi 100 dong.
     */
    @Transactional(readOnly = true)
    public Page<CertificationReviewSummaryResponse> listCertificationsForReview(CertificationStatus status,
            Pageable pageable) {
        Page<TaskerCertification> page = certificationRepository.findByStatus(status, pageable);
        List<UUID> accountIds = page.map(TaskerCertification::getAccountId).toList();
        Map<UUID, UserProfile> profileByAccountId = profileRepository.findByAccountIdIn(accountIds).stream()
                .collect(Collectors.toMap(UserProfile::getAccountId, profile -> profile));
        Map<UUID, ServiceCategory> categoryById = categoryRepository
                .findAllById(page.map(TaskerCertification::getCategoryId).toList())
                .stream()
                .collect(Collectors.toMap(ServiceCategory::getId, category -> category));
        Map<UUID, Boolean> kycVerifiedByAccountId = kycRepository.findLatestByAccountIdIn(accountIds).stream()
                .collect(Collectors.toMap(KycVerification::getAccountId, kyc -> kyc.getStatus() == KycStatus.VERIFIED));
        return page.map(certification -> CertificationReviewSummaryResponse.from(certification,
                profileByAccountId.get(certification.getAccountId()),
                categoryById.get(certification.getCategoryId()),
                kycVerifiedByAccountId.getOrDefault(certification.getAccountId(), false)));
    }

    /**
     * Admin duyet mot lan nop chung chi - chuyen ca chung chi lan ho so ky nang cua category
     * do sang VERIFIED. Chan cung neu tai khoan nop chung chi chua co KYC VERIFIED (xem
     * requireKycVerified) - submitSkill() khong con chan o buoc nop, nen phai chan lai o day.
     */
    @Transactional
    public TaskerSkillResponse approve(UUID certificationId, UUID adminAccountId) {
        TaskerCertification certification = requirePendingReview(certificationId);
        requireKycVerified(certification.getAccountId());
        Instant now = clock.instant();
        certification.approve(adminAccountId, now);
        TaskerSkillProfile profile = requireSkillProfile(certification.getAccountId(), certification.getCategoryId());
        profile.markVerified(now);
        // Bao Tasker biet ket qua qua chuong thong bao (2026-10-28) - truoc day chi thay khi tu mo man hinh Ky nang.
        eventPublisher.publishEvent(new CertificationApprovedEvent(certification.getAccountId(),
                certification.getCategoryId(), resolveCategoryName(certification.getCategoryId())));
        return toResponse(profile, certification);
    }

    /** Admin tu choi mot lan nop chung chi kem ly do - ho so ky nang cua category do quay lai REJECTED. */
    @Transactional
    public TaskerSkillResponse reject(UUID certificationId, UUID adminAccountId, RejectCertificationRequest request) {
        TaskerCertification certification = requirePendingReview(certificationId);
        Instant now = clock.instant();
        certification.reject(adminAccountId, request.rejectionReason(), now);
        TaskerSkillProfile profile = requireSkillProfile(certification.getAccountId(), certification.getCategoryId());
        profile.markRejected(now);
        // Bao Tasker biet ket qua kem ly do qua chuong thong bao (2026-10-28).
        eventPublisher.publishEvent(new CertificationRejectedEvent(certification.getAccountId(),
                certification.getCategoryId(), resolveCategoryName(certification.getCategoryId()),
                request.rejectionReason()));
        return toResponse(profile, certification);
    }

    /**
     * Chinh chu tu huy lan nop chung chi cua minh khi con dang PENDING_REVIEW - khac
     * approve/reject (do Admin xu ly). Kiem tra accountId khop truoc, nem
     * CERTIFICATION_NOT_FOUND (khong phai loi rieng "khong phai chu") neu khong khop, tranh
     * lo cho biet mot ban ghi voi id do co ton tai hay khong. Moi category chi co dung 1
     * chung chi dang cho duyet tai mot thoi diem (submitSkill chan nop chong khi con PENDING),
     * nen huy chung chi nay tuong duong huy ca chu ky nop dang cho cua category do - danh dau
     * luon ho so ky nang sang CANCELLED, giong het cach reject() danh dau sang REJECTED.
     */
    @Transactional
    public TaskerSkillResponse cancel(UUID accountId, UUID certificationId) {
        TaskerCertification certification = requirePendingReview(certificationId);
        if (!certification.getAccountId().equals(accountId)) {
            throw new BusinessException(ErrorCode.CERTIFICATION_NOT_FOUND);
        }
        Instant now = clock.instant();
        certification.cancel();
        TaskerSkillProfile profile = requireSkillProfile(certification.getAccountId(), certification.getCategoryId());
        profile.markCancelled(now);
        return toResponse(profile, certification);
    }

    /**
     * Tim theo id, bat buoc dang o trang thai PENDING_REVIEW moi duoc duyet/tu choi/huy.
     * Dung findByIdForUpdate (SELECT ... FOR UPDATE) thay vi findById thuong - chan race
     * condition khi Admin duyet/tu choi va chinh chu tu huy dung luc gan nhu dong thoi, cung
     * ly do voi KycVerificationService.requirePendingReview.
     */
    private TaskerCertification requirePendingReview(UUID certificationId) {
        TaskerCertification certification = certificationRepository.findByIdForUpdate(certificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CERTIFICATION_NOT_FOUND));
        if (certification.getStatus() != CertificationStatus.PENDING_REVIEW) {
            throw new BusinessException(ErrorCode.CERTIFICATION_NOT_PENDING_REVIEW);
        }
        return certification;
    }

    /** Ten nhom dich vu de dua vao thong bao Admin duyet/tu choi chung chi, roi ve cum chung chung neu khong tim thay. */
    private String resolveCategoryName(UUID categoryId) {
        return categoryRepository.findById(categoryId).map(ServiceCategory::getName).orElse("nhóm dịch vụ");
    }

    private TaskerSkillProfile requireSkillProfile(UUID accountId, UUID categoryId) {
        return skillRepository.findByAccountIdAndCategoryId(accountId, categoryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SKILL_NOT_FOUND));
    }

    private TaskerCertification latestCertificationOrNull(UUID accountId, UUID categoryId) {
        return certificationRepository.findFirstByAccountIdAndCategoryIdOrderBySubmittedAtDesc(accountId, categoryId)
                .orElse(null);
    }

    private TaskerSkillResponse toResponse(TaskerSkillProfile profile, TaskerCertification latestCertification) {
        UUID latestId = latestCertification != null ? latestCertification.getId() : null;
        CertificationStatus latestStatus = latestCertification != null ? latestCertification.getStatus() : null;
        String latestRejectionReason = latestCertification != null ? latestCertification.getRejectionReason() : null;
        String latestCertificateNumber = latestCertification != null && latestCertification.getCertificateNumberEnc() != null
                ? encryptionService.decrypt(latestCertification.getCertificateNumberEnc())
                : null;
        String latestIssuingAuthority = latestCertification != null ? latestCertification.getIssuingAuthority() : null;
        LocalDate latestIssuedDate = latestCertification != null ? latestCertification.getIssuedDate() : null;
        return new TaskerSkillResponse(profile.getCategoryId(), profile.getYearsExperience(), profile.getPriceMin(),
                profile.getPriceMax(), profile.getVerificationStatus(), profile.getVerifiedAt(),
                profile.isAcceptsDirectInvites(), latestId, latestStatus, latestRejectionReason,
                latestCertificateNumber, latestIssuingAuthority, latestIssuedDate);
    }

    private CertificationReviewResponse toReviewResponse(TaskerCertification certification) {
        String certificateNumber = certification.getCertificateNumberEnc() != null
                ? encryptionService.decrypt(certification.getCertificateNumberEnc())
                : null;
        String fileKey = encryptionService.decrypt(certification.getFileUrlEnc());
        return new CertificationReviewResponse(
                certification.getId(),
                certification.getCertificateTypeId(),
                certificateNumber,
                certification.getIssuingAuthority(),
                certification.getIssuedDate(),
                certification.getExpiryDate(),
                s3Service.createPresignedGetUrl(fileKey, VIEW_URL_TTL),
                certification.getExperienceProofUrl(),
                certification.getClaimedExperienceYears(),
                certification.getStatus(),
                certification.getRejectionReason(),
                certification.getSubmittedAt(),
                certification.getReviewedAt());
    }

    /** Category phai ton tai va con hien hanh - khong cho khai bao ky nang cho danh muc bi vo hieu hoa. */
    private void requireCategoryExists(UUID categoryId) {
        if (categoryRepository.findById(categoryId).filter(category -> category.isActive()).isEmpty()) {
            throw new BusinessException(ErrorCode.CATEGORY_NOT_FOUND);
        }
    }

    /**
     * Chan cung o buoc submitSkill(): tai khoan phai da tung nop it nhat 1 lan KYC (bat ky
     * trang thai nao, khong bat buoc VERIFIED - xem KYC_NOT_SUBMITTED khac KYC_NOT_VERIFIED
     * o requireKycVerified ben duoi). Dieu huong Tasker lam KYC truoc khi khai bao ky nang,
     * nhung khong bat cho duyet KYC xong moi duoc nop tiep chung chi.
     */
    private void requireKycSubmitted(UUID accountId) {
        if (kycRepository.findFirstByAccountIdOrderBySubmittedAtDesc(accountId).isEmpty()) {
            throw new BusinessException(ErrorCode.KYC_NOT_SUBMITTED);
        }
    }

    /**
     * Chan cung o buoc approve(): tai khoan nop chung chi phai co lan nop KYC gan nhat va
     * dang VERIFIED - xem quyet dinh o docs/PROGRESS-USER-MODULE.md.
     */
    private void requireKycVerified(UUID accountId) {
        boolean verified = kycRepository.findFirstByAccountIdOrderBySubmittedAtDesc(accountId)
                .map(kyc -> kyc.getStatus() == KycStatus.VERIFIED)
                .orElse(false);
        if (!verified) {
            throw new BusinessException(ErrorCode.KYC_NOT_VERIFIED);
        }
    }

    /** certificateTypeId phai nam trong danh sach chung chi duoc chap nhan cho category nay (Buoc 5). */
    private void requireValidCertificateType(UUID categoryId, UUID certificateTypeId) {
        List<CategoryCertificateRequirement> requirements = requirementRepository.findByCategoryId(categoryId);
        boolean valid = requirements.stream()
                .anyMatch(requirement -> requirement.getCertificateTypeId().equals(certificateTypeId));
        if (!valid) {
            throw new BusinessException(ErrorCode.INVALID_CERTIFICATE_TYPE_FOR_CATEGORY);
        }
    }

    /** Ngay het han (neu co) khong duoc truoc ngay cap (neu co). */
    private void requireDateOrder(LocalDate issuedDate, LocalDate expiryDate) {
        if (issuedDate != null && expiryDate != null && expiryDate.isBefore(issuedDate)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Ngày hết hạn không được trước ngày cấp.");
        }
    }

    /**
     * Gia tham khao min-max la cap "tat ca hoac khong co gi": bo trong ca hai van hop le (Tasker
     * chua muon cong bo gia), nhung da nhap mot dau thi phai nhap du ca hai - va gia toi da phai
     * lon hon gia toi thieu. Bien do tung gia (50.000 d - 10.000.000 d) do Bean Validation lo o
     * SubmitSkillRequest, day chi lo phan lien-field ma annotation khong dien ta duoc.
     */
    private void requirePriceRange(Long priceMin, Long priceMax) {
        if ((priceMin == null) != (priceMax == null)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Nhập đủ cả giá tối thiểu và giá tối đa, hoặc bỏ trống cả hai.");
        }
        if (priceMin != null && priceMax <= priceMin) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "Giá tối đa phải lớn hơn giá tối thiểu.");
        }
    }

    /**
     * Chan client gui object key khong thuoc prefix "certificates/{accountId}/{categoryId}/"
     * cua chinh minh - cung ly do nhu requireOwnKycPrefix o KycVerificationService (Buoc 4).
     */
    private void requireOwnCertificatePrefix(UUID accountId, UUID categoryId, String fileKey) {
        String expectedPrefix = "certificates/" + accountId + "/" + categoryId + "/";
        if (!fileKey.startsWith(expectedPrefix)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Object key file chứng chỉ không hợp lệ.");
        }
    }
}
