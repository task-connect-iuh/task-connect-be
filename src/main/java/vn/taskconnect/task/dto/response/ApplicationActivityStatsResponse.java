package vn.taskconnect.task.dto.response;

/**
 * Chi so hoat dong ung tuyen cho man "Hieu qua ho so" (2026-11-11), tinh san cho ca hai vai - FE dung phan cua vai dang chon.
 *
 * @param taskerDecidedCount          so don Tasker tu ung tuyen da co ket qua (duoc chon + bi tu choi + he thong tu choi)
 * @param taskerAcceptedCount         trong do so don duoc chon
 * @param taskerSuccessRatePercent    ty le nhan viec thanh cong = accepted / decided, lam tron so nguyen; null khi chua co don nao co ket qua
 * @param posterPublishedTaskCount    so viec Poster da dang len (khong tinh dang cho duyet / bi tu choi, co tinh viec da huy)
 * @param posterApplicationCount      tong don Tasker ung tuyen vao cac viec do (khong tinh hoi tham/loi moi)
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
