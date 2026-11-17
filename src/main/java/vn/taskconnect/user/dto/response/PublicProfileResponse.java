package vn.taskconnect.user.dto.response;

import java.util.List;
import java.util.UUID;
import vn.taskconnect.auth.api.dto.AccountSummary;
import vn.taskconnect.user.api.AvailabilityMode;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.api.LocationType;
import vn.taskconnect.user.entity.UserProfile;

/**
 * Ho so toi thieu, khong nhay cam, dung khi mot tai khoan xem ho so cua nguoi khac (vi du
 * Task/Review sau nay hien thi ten va khu vuc hoat dong cua Tasker). Khong lo addressText
 * chi tiet hay toa do chinh xac. bio duoc lo cong khai (khac addressText) vi la doan gioi
 * thieu ban than nguoi dung chu dong viet de nguoi khac doc, khong phai thong tin dinh vi.
 * verifiedSkills lo them cac nhom dich vu da VERIFIED de FE hien badge "Da xac minh" -
 * khong lo ho so PENDING/REJECTED, khong lo kinh nghiem/gia/chung chi. availability lo lich
 * ranh trong tuan (thu + khung gio) de Poster xem truoc Tasker ranh luc nao - khong nhay
 * cam, chi la thong tin tu khai khong qua duyet, giong het du lieu Tasker tu xem o
 * GET /users/me/tasker-availability. email/phone doc tu AuthAccount qua AuthFacade - lo ra
 * theo yeu cau nghiep vu (nguoi xem ho so can lien he truc tiep), null neu tai khoan khong
 * co (vd phone chua khai bao). preferredRadiusKm (them 2026-11-10, yeu cau nguoi dung) la ban kinh lam viec uu tien
 * Tasker tu khai - hien tren ho so cong khai phia Tasker, null neu chua khai bao. identityVerified (KYC da VERIFIED,
 * chi lo ket qua dung/sai, khong lo giay to) va availabilityMode (FLEXIBLE = gio linh hoat, null/CUSTOM = theo
 * availability) them 2026-11-10 de the Tasker hien tag "Da xac minh danh tinh" va "Gio linh hoat". locationType va
 * jobCategoryNames (ten cac nhom dich vu Poster thuong thue) them 2026-11-10 cho the Poster - la phan "Gioi thieu ngan"
 * ma Poster khai de Tasker doc truoc khi ung tuyen; KHONG lo arrivalNotes (luu y khi toi nha, co the chua chi dan ra vao nha).
 */
public record PublicProfileResponse(
        UUID accountId,
        String fullName,
        String avatarUrl,
        String bio,
        String operatingArea,
        Integer preferredRadiusKm,
        boolean identityVerified,
        AvailabilityMode availabilityMode,
        LocationType locationType,
        List<String> jobCategoryNames,
        List<PublicVerifiedSkillResponse> verifiedSkills,
        List<AvailabilitySlotResponse> availability,
        String email,
        String phone
) {

    /** Chuyen entity sang DTO cong khai, chi lay cac truong khong nhay cam, kem danh sach ky nang da xac minh va lich ranh do service lap rap san. */
    public static PublicProfileResponse from(UserProfile profile, List<PublicVerifiedSkillResponse> verifiedSkills,
            List<AvailabilitySlotResponse> availability, List<String> jobCategoryNames, AccountSummary account) {
        return new PublicProfileResponse(
                profile.getAccountId(),
                profile.getFullName(),
                profile.getAvatarUrl(),
                profile.getBio(),
                profile.getOperatingArea(),
                profile.getPreferredRadiusKm(),
                profile.getKycStatus() == KycStatus.VERIFIED,
                profile.getAvailabilityMode(),
                profile.getLocationType(),
                jobCategoryNames,
                verifiedSkills,
                availability,
                account != null ? account.email() : null,
                account != null ? account.phone() : null);
    }
}
