package vn.taskconnect.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.api.dto.VerifiedIdentitySummary;
import vn.taskconnect.user.entity.KycVerification;
import vn.taskconnect.user.repository.KycVerificationRepository;
import vn.taskconnect.user.repository.ServiceCategoryRepository;
import vn.taskconnect.user.repository.TaskerAvailabilityRepository;
import vn.taskconnect.user.repository.TaskerSkillProfileRepository;
import vn.taskconnect.user.repository.UserProfileRepository;

/**
 * Unit test (mock, khong DB) cho UserFacadeImpl.findVerifiedIdentity() - them cung voi
 * Checkpoint 7 cua module Payment (lien ket tai khoan ngan hang can xac thuc ten khop KYC).
 */
class UserFacadeImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-10-12T10:00:00Z");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    private final UserProfileRepository profileRepository = mock(UserProfileRepository.class);
    private final ServiceCategoryRepository categoryRepository = mock(ServiceCategoryRepository.class);
    private final TaskerSkillProfileRepository skillProfileRepository = mock(TaskerSkillProfileRepository.class);
    private final TaskerAvailabilityRepository availabilityRepository = mock(TaskerAvailabilityRepository.class);
    private final KycVerificationRepository kycVerificationRepository = mock(KycVerificationRepository.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final UserFacadeImpl facade = new UserFacadeImpl(profileRepository, categoryRepository,
            skillProfileRepository, availabilityRepository, kycVerificationRepository, clock);

    @Test
    void should_returnFullNameOnId_when_accountHasVerifiedKyc() {
        KycVerification kyc = new KycVerification(UUID.randomUUID(), ACCOUNT_ID, "Nguyễn Văn Đức",
                LocalDate.of(1995, 1, 1), null, new byte[] {1}, new byte[] {2}, new byte[] {3}, new byte[] {4},
                FIXED_NOW);
        kyc.approve(UUID.randomUUID(), FIXED_NOW);
        when(kycVerificationRepository.findFirstByAccountIdAndStatusOrderBySubmittedAtDesc(eq(ACCOUNT_ID),
                eq(KycStatus.VERIFIED))).thenReturn(Optional.of(kyc));

        Optional<VerifiedIdentitySummary> result = facade.findVerifiedIdentity(ACCOUNT_ID);

        assertThat(result).isPresent();
        assertThat(result.get().fullNameOnId()).isEqualTo("Nguyễn Văn Đức");
        assertThat(result.get().accountId()).isEqualTo(ACCOUNT_ID);
    }

    @Test
    void should_returnEmpty_when_accountNeverHadVerifiedKyc() {
        // Co the dang co 1 lan nop khac VERIFYING/REJECTED, nhung KHONG tung VERIFIED - phai
        // tra rong, khong duoc lay nham lan nop chua/khong con hop le.
        when(kycVerificationRepository.findFirstByAccountIdAndStatusOrderBySubmittedAtDesc(eq(ACCOUNT_ID),
                eq(KycStatus.VERIFIED))).thenReturn(Optional.empty());

        Optional<VerifiedIdentitySummary> result = facade.findVerifiedIdentity(ACCOUNT_ID);

        assertThat(result).isEmpty();
    }
}
