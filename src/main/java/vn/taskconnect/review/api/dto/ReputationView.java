package vn.taskconnect.review.api.dto;

import java.util.UUID;
import vn.taskconnect.review.api.ReputationRole;

/**
 * Diem uy tin cua 1 tai khoan trong MOT vai tro (OQ-06, quyet dinh nguoi dung 2026-11-09): trung binh cong don gian
 * cua so sao (1-5) cac danh gia da CONG KHAI ma tai khoan nay nhan duoc voi vai {@code role} (Poster va Tasker tinh
 * rieng, khong gop). averageScore lam tron 2 chu so thap phan, null khi chua co danh gia cong khai nao
 * (reviewCount = 0) - UI hien "chua co danh gia" thay vi 0 sao.
 */
public record ReputationView(UUID accountId, ReputationRole role, Double averageScore, long reviewCount) {
}
