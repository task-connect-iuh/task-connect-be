package vn.taskconnect.notification.api.dto;

import java.util.UUID;

/**
 * Du lieu cho ca 5 thong bao cua luong "Poster moi truc tiep Tasker" (nhan/chap nhan/tu
 * choi/het han/thu hoi) - MOT record dung chung thay vi 5 record gan nhu giong het nhau, vi 5
 * loai nay chi khac nhau o NGUOI NHAN va cau chu, khong khac nhau o du lieu can mang theo.
 *
 * <p>{@code recipientId} luon la nguoi se thay thong bao (Tasker cho RECEIVED/REVOKED, Poster
 * cho ACCEPTED/DECLINED/EXPIRED), {@code counterpartName} la ten cua ben con lai trong cau
 * thong bao. {@code recipientEmail} CHI can cho TASK_INVITE_RECEIVED (loai duy nhat gui them
 * email, giu lai hanh vi cua TaskerInviteNotice cu da xoa) - null voi 4 loai con lai.
 */
public record TaskInviteNotice(UUID recipientId, String recipientEmail, UUID taskId, UUID applicationId,
        String taskTitle, String counterpartName) {

    /** Khong lo email ra log - cung ly do voi TaskerInviteNotice cu (rule 13). */
    @Override
    public String toString() {
        return "TaskInviteNotice[recipientId=" + recipientId + ", recipientEmail=***, taskId=" + taskId
                + ", applicationId=" + applicationId + ", taskTitle=" + taskTitle
                + ", counterpartName=" + counterpartName + "]";
    }
}
