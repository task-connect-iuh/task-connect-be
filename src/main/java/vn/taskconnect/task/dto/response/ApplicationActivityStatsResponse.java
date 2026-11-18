package vn.taskconnect.task.dto.response;

/**
 * Chi so hoat dong ung tuyen cho man "Hieu qua ho so" (2026-11-11), tinh san cho ca hai vai - FE dung phan cua vai dang chon.
 *
 * @param taskerDecidedCount          so don Tasker tu ung tuyen da co ket qua (duoc chon + bi tu choi + he thong tu choi)
 * @param taskerAcceptedCount         trong do so don duoc chon
 * @param taskerSuccessRatePercent    ty le nhan viec thanh cong = accepted / decided, lam tron so nguyen; null khi chua co don nao co ket qua
 * @param posterPublishedTaskCount    so viec Poster da het giai doan nhan ung vien (ASSIGNED/COMPLETED/CLOSED/EXPIRED; khong tinh viec con OPEN hay da huy) - mau so cua trung binh
 * @param posterApplicationCount      tong don Tasker ung tuyen vao dung cac viec do (khong tinh hoi tham/loi moi)
 * @param posterAvgApplicationsPerTask ung tuyen trung binh moi viec, lam tron 1 chu so thap phan; null khi chua dang viec nao
 */
public record ApplicationActivityStatsResponse(
        long taskerDecidedCount,
        long taskerAcceptedCount,
        Integer taskerSuccessRatePercent,
        long posterPublishedTaskCount,
        long posterApplicationCount,
        Double posterAvgApplicationsPerTask
) {
}
