package vn.taskconnect.complaint.dto.request;

import java.util.List;

/**
 * Gui 1 tin nhan van ban tu do vao thread khieu nai - POST /complaints/{id}/messages. body
 * duoc phep rong (man "Dinh kem anh/video" cho gui tep khong kem chu) - ComplaintFacadeImpl.
 * sendMessage() tu kiem tra phai co it nhat body HOAC 1 tep dinh kem (CPL_MESSAGE_EMPTY neu ca
 * hai deu rong), khong dung @NotBlank o tang DTO nua vi no chi kiem duoc 1 truong rieng le.
 */
public record SendComplaintMessageRequest(
        String body,
        List<String> attachmentFileUrls
) {
}
