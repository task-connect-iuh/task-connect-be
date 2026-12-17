package vn.taskconnect.admin.dto.response;

import java.math.BigDecimal;

/**
 * Cac nguong van hanh FE can doc de hien thi (vd widget xem truoc phi luc soan PRICE_PROPOSAL,
 * dac ta muc 4; gioi han dinh kem chat them 2026-09-26) - dung cho GET /api/v1/system-parameters,
 * moi tai khoan da dang nhap goi duoc.
 */
public record SystemParametersResponse(
        BigDecimal platformFeeRate,
        int maxConcurrentInvitesPerTask,
        long inviteExpiryHours,
        long chatMessageRecallWindowMinutes,
        int chatMaxPinnedMessagesPerChannel,
        int chatImageMaxCountPerMessage,
        long chatImageMaxSizeMb,
        int chatVideoMaxCountPerMessage,
        long chatVideoMaxSizeMb,
        long chatVideoMaxDurationSeconds,
        int chatFileMaxCountPerMessage,
        long chatFileMaxSizeMb,
        long chatVoiceMaxDurationSeconds,
        long chatVoiceMaxSizeMb,
        long escrowPaymentTimeoutMinutes,
        // Them 2026-11-05 - khoang cach toi thieu (phut) giua gio hen 2 viec cua cung Tasker (V104, mac dinh 180);
        // FE dung de canh bao 2 viec da nhan sat gio, khong hardcode.
        long bookingConflictWindowMinutes,
        // Them 2026-11-13 (V114) - gio hen viec OPEN phai cach hien tai it nhat bay nhieu phut (mac dinh 180) va
        // an han (gio) truoc khi viec co ung vien tu het han (mac dinh 24); FE dung de validate/hien nhac, khong hardcode.
        long taskMinLeadMinutes,
        long taskExpiryGraceHours,
        // Them 2026-11-15 (V115) - so gio toi da tu luc dang den gio hen de viec duoc coi la viec gap (mac dinh 6);
        // FE dung de bao truoc "viec nay se duoc gan nhan Viec gap" luc Poster chon gio, khong hardcode.
        long taskUrgentWindowHours,
        // Them 2026-11-16 (V117) - so phut truoc gio hen ma de xuat doi gio tu het han va khong tao/dong y duoc nua (mac dinh 60);
        // FE dung de vo hieu hoa nut "Doi gio" sau moc nay, khong hardcode.
        long rescheduleProposalExpiryLeadMinutes,
        // Them 2026-11-16 (V119) - Tasker chi bam duoc "Bat dau di chuyen" khi con toi da so phut nay toi gio hen (mac dinh 180);
        // FE dung de vo hieu hoa nut va hien gio mo khoa, khong hardcode.
        long bookingStartMovingLeadMinutes,
        // Them 2026-12-17 (V152) - Tasker con CONFIRMED qua gio hen bao nhieu phut (mac dinh 30) thi bi canh bao
        // (BOOKING_NO_SHOW_WARNING), va qua gio hen bao nhieu gio (mac dinh 2) thi Poster huy duoc vi khong den
        // (cancel-no-show); FE dung de hien canh bao/tinh moc nut, khong hardcode.
        long bookingNoShowWarningMinutes,
        long bookingNoShowCancelHours
) {
}
