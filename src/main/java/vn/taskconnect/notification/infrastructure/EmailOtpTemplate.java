package vn.taskconnect.notification.infrastructure;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

/**
 * Toan bo noi dung tieng Viet cua email OTP gom ve mot cho (rule 22 -
 * "Chuoi van ban hardcode rai rac - gom vao mot cho de de soat"). Sentence case,
 * ngoi thu hai, khong dau cham than, khong emoji.
 *
 * <p>Public: duoc goi tu package {@code notification.service}.
 */
@Component
public class EmailOtpTemplate {

    public String verificationSubject() {
        return "Mã xác minh TaskConnect của bạn";
    }

    public String verificationBody(String otp, Duration validFor) {
        long minutes = validFor.toMinutes();
        return "Mã xác minh của bạn là: " + otp + "\n\n"
                + "Mã có hiệu lực trong " + minutes + " phút. Nếu bạn không yêu cầu mã này, "
                + "hãy bỏ qua email này.\n\n"
                + "TaskConnect";
    }

    public String loginOtpSubject() {
        return "Mã đăng nhập TaskConnect của bạn";
    }

    public String loginOtpBody(String otp, Duration validFor) {
        long minutes = validFor.toMinutes();
        return "Có người vừa đăng nhập tài khoản TaskConnect của bạn bằng đúng mật khẩu. "
                + "Mã xác thực hai lớp là: " + otp + "\n\n"
                + "Mã có hiệu lực trong " + minutes + " phút. Không chia sẻ mã này với bất kỳ ai. "
                + "Nếu không phải bạn, hãy đổi mật khẩu ngay trong Cài đặt → Tài khoản & bảo mật.\n\n"
                + "TaskConnect";
    }

    public String passwordResetSubject() {
        return "Mã đặt lại mật khẩu TaskConnect của bạn";
    }

    public String passwordResetBody(String otp, Duration validFor) {
        long minutes = validFor.toMinutes();
        return "Mã đặt lại mật khẩu của bạn là: " + otp + "\n\n"
                + "Mã có hiệu lực trong " + minutes + " phút. Không chia sẻ mã này với bất kỳ ai. "
                + "Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.\n\n"
                + "TaskConnect";
    }

    public String emailChangeOldOtpSubject() {
        return "Mã xác minh email hiện tại của bạn";
    }

    public String emailChangeOldOtpBody(String otp, Duration validFor) {
        long minutes = validFor.toMinutes();
        return "Bạn vừa yêu cầu đổi email cho tài khoản TaskConnect. Mã xác minh email hiện tại "
                + "của bạn là: " + otp + "\n\n"
                + "Mã có hiệu lực trong " + minutes + " phút. Nếu bạn không yêu cầu đổi email, "
                + "hãy bỏ qua email này.\n\n"
                + "TaskConnect";
    }

    public String emailChangeNewOtpSubject() {
        return "Mã xác minh email mới của bạn";
    }

    public String emailChangeNewOtpBody(String otp, Duration validFor) {
        long minutes = validFor.toMinutes();
        return "Mã xác minh cho email mới của bạn là: " + otp + "\n\n"
                + "Mã có hiệu lực trong " + minutes + " phút. Nếu bạn không yêu cầu đổi email, "
                + "hãy bỏ qua email này.\n\n"
                + "TaskConnect";
    }

    public String emailChangedOldNoticeSubject() {
        return "Email tài khoản TaskConnect của bạn đã được thay đổi";
    }

    public String emailChangedOldNoticeBody(String maskedNewEmail) {
        return "Bạn đã thay đổi email của mình sang " + maskedNewEmail + ".\n\n"
                + "Nếu không phải bạn thực hiện thay đổi này, hãy liên hệ hỗ trợ ngay.\n\n"
                + "TaskConnect";
    }

    public String passwordChangedSubject() {
        return "Mật khẩu tài khoản TaskConnect của bạn đã được thay đổi";
    }

    public String passwordChangedBody() {
        return "Mật khẩu tài khoản TaskConnect của bạn vừa được thay đổi, các thiết bị đang đăng nhập "
                + "đã bị đăng xuất.\n\n"
                + "Nếu không phải bạn thực hiện thay đổi này, hãy đặt lại mật khẩu ngay và liên hệ hỗ trợ.\n\n"
                + "TaskConnect";
    }

    public String newDeviceLoginSubject() {
        return "Đăng nhập mới vào tài khoản TaskConnect của bạn";
    }

    /** Gio hien thi theo gio Viet Nam - nguoi nhan la nguoi dung Viet, khong dung UTC cua may chu. */
    private static final DateTimeFormatter LOGIN_TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public String newDeviceLoginBody(String deviceLabel, String ipAddress, Instant loggedInAt) {
        StringBuilder body = new StringBuilder("Tài khoản TaskConnect của bạn vừa được đăng nhập từ một thiết bị mới.\n\n")
                .append("Thiết bị: ").append(deviceLabel).append('\n');
        if (ipAddress != null && !ipAddress.isBlank()) {
            body.append("Địa chỉ IP: ").append(ipAddress).append('\n');
        }
        body.append("Thời gian: ").append(LOGIN_TIME_FORMAT.format(loggedInAt)).append("\n\n")
                .append("Nếu là bạn, bạn không cần làm gì thêm. Nếu không phải bạn, hãy đặt lại mật khẩu ngay, "
                        + "đăng xuất các thiết bị lạ tại Cài đặt → Tài khoản & bảo mật và liên hệ hỗ trợ.\n\n")
                .append("Bạn có thể tắt email này trong Cài đặt → Tài khoản & bảo mật.\n\n")
                .append("TaskConnect");
        return body.toString();
    }

    public String emailChangedWelcomeSubject() {
        return "Đổi email thành công";
    }

    public String emailChangedWelcomeBody() {
        return "Chúc mừng bạn đã đổi email thành công. Từ nay bạn đăng nhập TaskConnect bằng "
                + "địa chỉ email này.\n\n"
                + "TaskConnect";
    }

    /** Tieu de email bao Tasker duoc Poster moi truc tiep lam mot cong viec (module Matching). */
    public String taskerInvitedSubject() {
        return "Bạn vừa được mời làm một công việc trên TaskConnect";
    }

    /** Noi dung email bao Tasker duoc moi, kem tieu de cong viec de nhan biet nhanh. */
    public String taskerInvitedBody(String taskTitle) {
        return "Một Task Poster vừa mời bạn làm việc: \"" + taskTitle + "\".\n\n"
                + "Vào ứng dụng TaskConnect, mục Lời mời để xem chi tiết và phản hồi.\n\n"
                + "TaskConnect";
    }
}
