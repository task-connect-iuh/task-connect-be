package vn.taskconnect.review.dto.response;

import vn.taskconnect.review.api.dto.ReputationView;

/**
 * Hai diem uy tin cua chinh nguoi goi, tach theo vai (OQ-06, V108): asTasker la diem khi lam Tasker (nguoi nhan
 * viec), asPoster la diem khi lam Poster (nguoi dang viec). Moi diem co the chua co danh gia nao (averageScore null).
 */
public record MyReputationResponse(ReputationView asTasker, ReputationView asPoster) {
}
