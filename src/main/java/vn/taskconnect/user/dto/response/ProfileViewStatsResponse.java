package vn.taskconnect.user.dto.response;

/**
 * So luot xem ho so cong khai trong cua so gan day (man "Hieu qua ho so").
 *
 * @param days      do dai cua so tinh bang ngay (mac dinh 30)
 * @param viewCount so luot xem trong cua so do; moi lan tai khoan KHAC mo ho so la 1 luot
 */
public record ProfileViewStatsResponse(int days, long viewCount) {
}
