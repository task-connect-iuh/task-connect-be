package vn.taskconnect.chat.api;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import vn.taskconnect.common.time.AppTimeZone;

/**
 * Noi dung SYSTEM message chuan hoa, dat mot noi duy nhat de moi module (Task goi khi mo/dong
 * kenh, Chat tu dung khi lazy-create) dung chung, tranh sai lech copy. Cac chuoi lay dung
 * nguyen van dac ta TaskConnect_Chat_ImplementationSpec.md muc 2 va 5;
 * posterRejectedManually() va TASK_ASSIGNED_TO_ANOTHER la phan MO RONG ngoai dac ta (nut Tu
 * choi thu cong giu lai theo yeu cau nguoi dung, xem docs/PROGRESS-CHAT-MODULE.md) - can duyet
 * lai theo .claude/rules/22-vietnamese-copy.md truoc khi FE dung that.
 */
public final class ChatSystemMessages {

    /** Cascade tu dong khi UC11 chon xong 1 ung vien (Round B4) - dung lai dung chuoi da co o ErrorCode.TASK_ALREADY_ASSIGNED. */
    public static final String TASK_ASSIGNED_TO_ANOTHER = "Công việc đã được giao cho Tasker khác.";

    /**
     * SYSTEM message vao kenh cua ung vien THANG khi Poster bam "Chon nguoi nay" (UC11) - dac ta
     * khong cho san chuoi chinh xac cho truong hop nay (chi co san TASK_ASSIGNED_TO_ANOTHER cho
     * cac ung vien thua), suy luan theo van phong cac message khac. Them 2026-09-21 theo bao cao
     * nguoi dung: truoc day kenh cua ung vien thang khong nhan duoc thong bao gi ca khi duoc
     * chon, khong doi xung voi cac ung vien thua (xem docs/PROGRESS-CHAT-MODULE.md).
     * 2026-11-08: tam viet TRUNG TINH vi tin hien cho CA hai ben ("đã chọn bạn" bi hieu nham o phia Poster).
     * 2026-11-11: tin nay nay chi gui cho Tasker thang (ChatAudience.TASKER) nen xung "bạn" lai duoc.
     */
    public static String taskerConfirmed(String posterName) {
        return posterName + " đã chọn bạn cho công việc này.";
    }

    /** SYSTEM message khi tien trinh nen tu dong danh dau 1 loi moi INVITED qua han (Round B5, dac ta muc 8). */
    public static final String INVITE_EXPIRED = "Lời mời đã hết hạn do không có phản hồi.";

    /**
     * SYSTEM message khi Poster tu huy cong viec luc con OPEN/PENDING_REVIEW (UC07) - gui vao
     * TAT CA kenh con OPEN cua cac don ung tuyen thuoc task nay kem dong kenh (xem
     * TaskService.cancelTask), MO RONG ngoai dac ta Chat goc.
     */
    public static final String TASK_CANCELLED_BY_POSTER = "Công việc đã bị huỷ.";

    /**
     * SYSTEM message khi cong viec tu dong het han vi qua gio hen (+ an han) ma chua giao ai (2026-11-13,
     * TaskExpiryService) - gui vao TAT CA kenh con OPEN cua task kem dong kenh (chi xem), giong
     * TASK_CANCELLED_BY_POSTER. Giong van trung tinh, khong tao ap luc (design system).
     */
    public static final String TASK_EXPIRED = "Công việc đã hết hạn vì quá giờ hẹn mà chưa chọn người làm.";

    /**
     * SYSTEM message khi Poster sua thanh cong vat tu (suppliesStatus/suppliesNote) HOAC
     * scheduledAt cua cong viec (UC07) - CHI gui vao kenh dang INQUIRING/INVITED, KHONG dong
     * kenh, kem ref_task_edit_id de FE hien nut "Xem chi tiết thay đổi" (xem TaskService.
     * updateTask). budgetAmount KHONG bao gio roi vao nhanh nay - bi khoa (BROAD_LOCK_FIELDS) tu
     * truoc khi toi duoc day neu con INQUIRING/INVITED.
     */
    public static final String TASK_UPDATED_BY_POSTER = "Poster vừa cập nhật thông tin công việc";

    /**
     * SYSTEM message vao kenh cua 1 don dang PENDING khi Poster doi "Thoi gian mong muon" (UC07
     * Tier 3) - don do chuyen sang TIME_CHANGED_NEEDS_RECONFIRM, can Tasker xac nhan lai hoac rut.
     */
    public static final String TASK_TIME_CHANGED_NEEDS_RECONFIRM =
            "Poster vừa đổi thời gian mong muốn. Hãy xác nhận lại nếu bạn vẫn nhận việc này.";

    /**
     * Nhu TASK_TIME_CHANGED_NEEDS_RECONFIRM nhung cho truong hop Poster CHOT gio lan dau (gio cu la
     * "thoa thuan", scheduledAt null) - Tasker ung tuyen luc chua biet gio nen copy noi "chot" thay
     * vi "doi". FE nhan dien theo noi dung nay (InboxPage.tsx, ChatDetailScreen.tsx).
     */
    public static final String TASK_TIME_SET_NEEDS_RECONFIRM =
            "Poster đã chốt thời gian cho công việc này. Hãy xác nhận lại nếu bạn vẫn nhận việc này.";

    /**
     * SYSTEM message vao kenh cua 1 don PENDING khi Poster tu choi de xuat gia cua Tasker (2026-11-06) - don
     * chuyen TIME_CHANGED_NEEDS_RECONFIRM, can Tasker xac nhan lai hoac rut. FE nhan dien theo noi dung nay de
     * hien the "Van nhan viec" (khac TASK_TIME_CHANGED_NEEDS_RECONFIRM o noi dung ly do). Noi dung viet TRUNG TINH
     * (khong xung "ban") vi cung 1 tin hien cho ca Poster lan Tasker va lam dong xem truoc o danh sach hop thu.
     */
    public static final String PRICE_REJECTED_NEEDS_RECONFIRM =
            "Poster đã từ chối đề xuất giá. Đơn đang chờ Tasker xác nhận vẫn nhận việc theo ngân sách đã đăng.";

    /** SYSTEM message khi Tasker bam "Van nhan viec" sau khi Poster doi thoi gian mong muon hoac tu choi de xuat gia (UC07 Tier 3). */
    public static String taskerReconfirmedAfterTimeChange(String taskerName) {
        return taskerName + " đã xác nhận vẫn nhận công việc này.";
    }

    /**
     * Dinh dang ngay gio theo .claude/rules/22-vietnamese-copy.md ("09/08 · 10:20", khong nam,
     * dau cham giua ngay va gio), gio Viet Nam (UTC+7) - du an chi phuc vu nguoi dung trong
     * nuoc, khong can xu ly da mui gio.
     */
    private static final DateTimeFormatter VN_DATETIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM · HH:mm")
            .withZone(AppTimeZone.VIETNAM);

    private static final DateTimeFormatter VN_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(AppTimeZone.VIETNAM);

    private ChatSystemMessages() {
        // Chi chua static method, khong tao instance.
    }

    /** SYSTEM message mo kenh khi Tasker ung tuyen thang (status PENDING, dac ta muc 2). */
    public static String taskerApplied(String taskerName) {
        return taskerName + " đã ứng tuyển vào công việc này.";
    }

    /** SYSTEM message mo kenh khi Tasker bam "Nhan tin hoi them" (status INQUIRING, dac ta muc 2). */
    public static String taskerInquiring(String taskerName) {
        return taskerName + " muốn tìm hiểu thêm về công việc này.";
    }

    /**
     * SYSTEM message khi Tasker bam "Ung tuyen" tu 1 don dang INQUIRING de chuyen thang thanh
     * PENDING - MO RONG ngoai dac ta muc 3 (ban dau chi nang cap qua acceptPriceProposal),
     * theo yeu cau nguoi dung 2026-09-21 (xem PROGRESS-TASK-TASKER-MODULE.md). Gui vao kenh
     * chat da mo san cua don hoi them, KHONG dong kenh.
     */
    public static String taskerAppliedFromInquiry(String taskerName) {
        return taskerName + " đã chính thức ứng tuyển vào công việc này.";
    }

    /** SYSTEM message mo kenh khi Poster moi truc tiep (status INVITED, dac ta muc 2, dung tu Round B5). */
    public static String posterInvited(String posterName) {
        return posterName + " đã gửi lời mời nhận công việc này.";
    }

    /**
     * SYSTEM message mo kenh khi Tasker ung tuyen kem "De nghi mot muc khac" (status PENDING,
     * yeu cau nguoi dung 2026-09-30) - dung cung mau voi posterInvited(), khac o cho ben mo kenh
     * la Tasker (nguoi ung tuyen) thay vi Poster (nguoi moi).
     */
    public static String taskerAppliedWithPriceProposal(String taskerName) {
        return taskerName + " đã ứng tuyển và đề nghị một mức giá khác.";
    }

    /** SYSTEM message khi Tasker rut mot don dang PENDING (dac ta muc 5 bang o cuoi). */
    public static String taskerWithdrewApplication(String taskerName) {
        return taskerName + " đã rút ứng tuyển.";
    }

    /** SYSTEM message khi Tasker dung mot don dang INQUIRING (dac ta muc 5 bang o cuoi). */
    public static String taskerStoppedInquiring(String taskerName) {
        return taskerName + " không tiếp tục tìm hiểu công việc này.";
    }

    /** SYSTEM message khi Poster tu choi thu cong 1 ung vien - NGOAI dac ta, xem Javadoc class. */
    public static String posterRejectedManually(String posterName) {
        return posterName + " đã từ chối ứng viên này.";
    }

    /** SYSTEM message khi Tasker tu choi mot loi moi truc tiep (INVITED, Round B5, dac ta muc 5/8). */
    public static String taskerDeclinedInvite(String taskerName) {
        return taskerName + " đã từ chối lời mời này.";
    }

    /** SYSTEM message khi Poster tu thu hoi loi moi Tasker chua phan hoi (INVITE_REVOKED, 2026-11-16). */
    public static String posterRevokedInvite(String posterName) {
        return posterName + " đã thu hồi lời mời này.";
    }

    /**
     * SYSTEM message khi 1 de xuat gia duoc Dong y (dac ta muc 3 khong cho san chuoi chinh
     * xac - suy luan theo van phong cac message khac, xem docs/PROGRESS-CHAT-MODULE.md).
     */
    public static String priceProposalAccepted(String accepterName, long amount) {
        return accepterName + " đã đồng ý mức giá " + formatVnd(amount) + ".";
    }

    /** SYSTEM message khi chinh nguoi tao Thu hoi de xuat gia con PROPOSED (dac ta muc 3). */
    public static String priceProposalWithdrawn(String proposerName) {
        return proposerName + " đã thu hồi đề xuất giá.";
    }

    /**
     * SYSTEM message khi ben con lai Tu choi de xuat gia con PROPOSED - PHAN BIET voi
     * priceProposalWithdrawn(), dung tu "đã bị từ chối" nhu dac ta muc 3 nhac toi, du dac ta
     * khong mo ta rieng nut Tu choi nay nhu mot bullet doc lap (suy luan, xem
     * docs/PROGRESS-CHAT-MODULE.md).
     */
    public static String priceProposalRejected(String rejecterName) {
        return rejecterName + " đã từ chối đề xuất giá.";
    }

    /**
     * SYSTEM message khi 1 de xuat doi lich duoc Dong y (Round B6, dac ta muc 9 khong cho san
     * chuoi chinh xac - suy luan theo van phong cac message xu ly de xuat khac, xem
     * docs/PROGRESS-CHAT-MODULE.md).
     */
    public static String rescheduleProposalAccepted(String accepterName, Instant newScheduledAt) {
        return accepterName + " đã đồng ý đổi lịch sang " + VN_DATETIME_FORMAT.format(newScheduledAt) + ".";
    }

    /** SYSTEM message khi chinh nguoi tao Thu hoi de xuat doi lich con PROPOSED (dac ta muc 9, cung co che voi price proposal). */
    public static String rescheduleProposalWithdrawn(String proposerName) {
        return proposerName + " đã thu hồi đề xuất đổi lịch.";
    }

    /** SYSTEM message khi ben con lai Tu choi de xuat doi lich con PROPOSED - phan biet voi rescheduleProposalWithdrawn(). */
    public static String rescheduleProposalRejected(String rejecterName) {
        return rejecterName + " đã từ chối đề xuất đổi lịch.";
    }

    /** SYSTEM message khi de xuat doi lich chua duyet tu het han (gan toi gio hen, qua gio de xuat, hoac viec da bat dau). */
    public static final String RESCHEDULE_PROPOSAL_EXPIRED = "Đề xuất đổi lịch đã hết hạn và được đóng tự động.";

    /** SYSTEM message khi cuoc goi thoai trong app khong duoc nghe (nguoi nhan khong online, khong nghe may, hoac nguoi goi huy). */
    public static String callMissed(String callerName, Instant at) {
        return "Cuộc gọi nhỡ từ " + callerName + " lúc " + VN_TIME_FORMAT.format(at) + ".";
    }

    /** SYSTEM message khi cuoc goi thoai da noi may ket thuc, kem thoi luong. */
    public static String callEnded(long durationSeconds) {
        long minutes = durationSeconds / 60;
        long seconds = durationSeconds % 60;
        return "Cuộc gọi đã kết thúc, thời lượng " + (minutes > 0 ? minutes + " phút " : "") + seconds + " giây.";
    }

    /**
     * SYSTEM message khi Poster dong y khoang gia 1 batch chi phi phat sinh dang PENDING (doi 2026-10-29
     * - duyet KHOANG GIA min/max, chua phai so tien chinh xac, xem TaskExtraCostBatch.approve()).
     */
    public static String extraCostApproved(String posterName, long minAmount, long maxAmount) {
        return posterName + " đã đồng ý khoảng giá " + formatVnd(minAmount) + " - " + formatVnd(maxAmount)
                + " cho khoản chi phí phát sinh. Hãy đi mua và xác nhận giá thực tế trong vòng 6 giờ.";
    }

    /** SYSTEM message khi Poster tu choi 1 batch chi phi phat sinh dang PENDING. */
    public static String extraCostRejected(String posterName) {
        return posterName + " đã từ chối khoản chi phí phát sinh.";
    }

    /** SYSTEM message khi Tasker tu thu hoi 1 batch chi phi phat sinh do chinh minh dang, dang PENDING. */
    public static String extraCostWithdrawn(String taskerName) {
        return taskerName + " đã thu hồi khoản chi phí phát sinh.";
    }

    /**
     * SYSTEM message khi Tasker xac nhan gia thuc te cho 1 batch dang APPROVED, chuyen CONFIRMED
     * (doi 2026-10-29) - tu luc nay Poster moi thuc su thanh toan.
     */
    public static String extraCostConfirmed(String taskerName, long totalAmount) {
        return taskerName + " đã xác nhận giá thực tế " + formatVnd(totalAmount)
                + " kèm hoá đơn cho khoản chi phí phát sinh.";
    }

    /**
     * SYSTEM message khi Tasker thu hoi 1 batch dang APPROVED (sau khi da duoc duyet khoang gia,
     * khac voi extraCostWithdrawn() dung cho batch dang PENDING) - kem ly do bat buoc (doi 2026-10-29).
     */
    public static String extraCostWithdrawnAfterApproval(String taskerName, String reasonLabel) {
        return taskerName + " đã thu hồi khoản chi phí phát sinh đã được duyệt. Lý do: " + reasonLabel + ".";
    }

    /**
     * SYSTEM message khi Tasker bam "Bat dau di chuyen" (2026-10-07, vong doi di chuyen/lam viec
     * that - MO RONG ngoai dac ta Chat goc, xem docs/PROGRESS-BOOKING-MODULE.md). Poster thay
     * duoc vi tri Tasker live qua WebSocket tu thoi diem nay.
     */
    public static String taskerStartedMoving(String taskerName) {
        return taskerName + " đã bắt đầu di chuyển đến nơi làm việc.";
    }

    /** SYSTEM message khi Tasker bam "Toi da den noi" (2026-10-07). */
    public static String taskerArrived(String taskerName) {
        return taskerName + " đã đến nơi làm việc.";
    }

    /**
     * SYSTEM message khi Tasker bam "Bao da xong" (2026-10-07) - truoc dot nay reportBookingDone()
     * khong gui thong bao gi ca, day la lo hong duoc va o dot nay.
     */
    public static String taskerReportedDone(String taskerName) {
        return taskerName + " đã báo công việc hoàn tất, đang chờ người đăng kiểm tra và xác nhận.";
    }

    /** SYSTEM message khi Tasker nop ket qua lam lai (2026-11-09) - xem Javadoc TaskApplicationService.submitRework(). */
    public static String taskerSubmittedRework(String taskerName) {
        return taskerName + " đã nộp kết quả làm lại, đang chờ bạn kiểm tra trong vòng 48 giờ.";
    }

    /** SYSTEM message khi Poster xac nhan ket qua lam lai dat yeu cau (2026-11-09). */
    public static String posterConfirmedRework() {
        return "Người đăng đã xác nhận kết quả làm lại đạt yêu cầu.";
    }

    /** SYSTEM message khi Poster tu choi ket qua lam lai, mo lai khieu nai (2026-11-09). */
    public static String posterRejectedRework(String reason) {
        return "Người đăng chưa đồng ý kết quả làm lại: " + reason + " Khiếu nại được mở lại để Admin phân xử.";
    }

    /**
     * SYSTEM message khi Poster bam "Xac nhan hoan tat" va giai ngan THAT thanh cong (2026-10-07,
     * quyet dinh nguoi dung) - gui cho Tasker, bao so tien THUC SU duoc chuyen ve tai khoan ngan hang da lien ket (da tru phi nen tang).
     * Chi Tasker thay (ChatAudience.TASKER) nen xung "bạn" (2026-11-11).
     */
    public static String paymentReleased(long taskerNetAmount) {
        return "Người đăng đã xác nhận hoàn tất. " + formatVnd(taskerNetAmount)
                + " đang được chuyển về tài khoản ngân hàng đã liên kết của bạn.";
    }

    /**
     * SYSTEM message khi Poster "Xac nhan hoan tat" cho 1 booking tra tien mat (PaymentMethod.
     * FEE_ONLY_ESCROW, quyet dinh nguoi dung 2026-10-15) - khac paymentReleased() o tren (khong
     * co tien nao duoc giai ngan ngay), bao Tasker ve nghia vu tu nop phi nen tang va han chot.
     * Chi Tasker thay (ChatAudience.TASKER) nen xung "Bạn" (2026-11-11).
     */
    public static String platformFeeObligationCreated(long amount, Instant dueAt) {
        return "Người đăng đã xác nhận hoàn tất. Bạn cần tự nộp phí nền tảng " + formatVnd(amount)
                + " trước " + VN_DATETIME_FORMAT.format(dueAt) + ".";
    }

    /**
     * SYSTEM message khi 1 ben gui danh gia TRUOC (danh gia con HIDDEN, cho ben kia gui) -
     * module Review, dot toi gian 2026-10-07. KHONG lo diem so/noi dung - chi bao "co danh gia
     * moi", dung tinh than "cong khai cung luc" cua ReviewVisibilityStatus.
     */
    public static String reviewSubmittedAwaitingCounterpart(String reviewerName) {
        return reviewerName + " đã gửi đánh giá. Đánh giá sẽ hiện ra khi cả hai cùng gửi.";
    }

    /**
     * SYSTEM message khi BEN THU HAI gui danh gia - ca hai danh gia cung cong khai ngay luc nay. Tu 2026-11-08
     * dong luon kenh chat (ReviewFacadeImpl.submit() goi closeChannelIfExists) nen bao kem viec dong.
     */
    public static final String REVIEWS_PUBLISHED =
            "Cả hai đã gửi đánh giá - xem ngay trong phần Đánh giá. Công việc đã hoàn tất, cuộc trò chuyện này đã đóng.";

    /**
     * SYSTEM message khi het cua so danh gia (ReviewWindowExpiryJob, 2026-11-09, quyet dinh nguoi dung) ma chua du
     * hai danh gia - kenh chat dong (chi xem lai). Viet TRUNG TINH, khong xung "ban" (hien cho ca hai ben) va
     * khong ghi so ngay cu the (so ngay doc tu tham so review_window_days).
     */
    public static final String REVIEW_WINDOW_EXPIRED =
            "Đã hết thời hạn đánh giá. Công việc đã hoàn tất, cuộc trò chuyện này đã đóng.";

    /**
     * SYSTEM message khi Poster huy 1 lich hen dang CONFIRMED truoc gio hen >= nguong
     * AdminFacade.getBookingCancellationWindowHours() (tinh nang moi 2026-11-11, quyet dinh
     * nguoi dung) - xem Javadoc BookingFacade.cancelByPoster().
     */
    public static String bookingCancelledByPoster(String posterName) {
        return posterName + " đã huỷ lịch hẹn này.";
    }

    /**
     * SYSTEM message khi he thong tu dong xac nhan hoan tat thay Poster sau khi qua
     * booking_auto_confirm_window_hours gio ke tu luc Tasker bao xong (V150, quyet dinh nguoi
     * dung 2026-11-28, dao nguoc "khong timeout" 2026-10-05) - hien cho CA HAI ben, khong gioi
     * han audience (khac paymentReleased()/platformFeeObligationCreated() chi rieng Tasker).
     */
    public static final String BOOKING_AUTO_CONFIRMED =
            "Hệ thống đã tự động xác nhận hoàn tất công việc do người đăng không phản hồi trong thời hạn quy định.";

    /**
     * SYSTEM message khi Poster tu bam "Huy booking" SAU khi da qua gio hen vi Tasker chua bam "Toi
     * da den noi" (V152, 2026-12-17, quyet dinh nguoi dung) - xem Javadoc
     * BookingFacade.cancelForNoShowByPoster().
     */
    public static String bookingCancelledForNoShowByPoster(String posterName) {
        return posterName + " đã huỷ lịch hẹn vì Tasker không đến đúng giờ hẹn.";
    }

    /**
     * SYSTEM message khi he thong tu dong huy booking vi qua han ma Tasker chua bam "Toi da den
     * noi" (V152, 2026-12-17, quyet dinh nguoi dung) - hien cho CA HAI ben, cung mau
     * BOOKING_AUTO_CONFIRMED.
     */
    public static final String BOOKING_CANCELLED_NO_SHOW_AUTOMATICALLY =
            "Hệ thống đã tự động huỷ lịch hẹn này do Tasker không đến trong thời hạn quy định.";

    /**
     * SYSTEM message khi Tasker tu huy giua chung (MOVING/ARRIVED/WORKING) vi ly do ca nhan (V152,
     * 2026-12-17, quyet dinh nguoi dung) - xem Javadoc BookingFacade.cancelMidJobByTasker().
     */
    public static String bookingCancelledMidJobByTasker(String taskerName) {
        return taskerName + " đã huỷ lịch hẹn này giữa chừng.";
    }

    /** Dinh dang tien theo .claude/rules/22-vietnamese-copy.md: dau cham ngan nghin, ky hieu ₫ sau co khoang trang. */
    private static String formatVnd(long amount) {
        return String.format("%,d", amount).replace(',', '.') + " ₫";
    }
}
