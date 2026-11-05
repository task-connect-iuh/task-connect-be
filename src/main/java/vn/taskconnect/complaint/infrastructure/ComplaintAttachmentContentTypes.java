package vn.taskconnect.complaint.infrastructure;

import java.util.Map;
import vn.taskconnect.common.storage.ImageContentTypes;
import vn.taskconnect.complaint.api.AttachmentFileType;

/**
 * Whitelist dinh dang file rieng cho chung cu khieu nai (IMAGE dung chung ImageContentTypes
 * voi avatar/KYC/chung chi, VIDEO co whitelist rieng mp4) - dung boi
 * ComplaintAttachmentUploadService khi xin presigned URL. Chi anh huong den viec CO xin
 * duoc URL hay khong (400 neu sai dinh dang), gioi han so luong (toi da 8 tep/khieu nai)
 * nam o ComplaintFacadeImpl.sendMessage().
 */
public final class ComplaintAttachmentContentTypes {

    /** Video: chi mp4 (H.264/AAC pho bien nhat, phat duoc truc tiep bang the <video> tren trinh duyet). */
    private static final Map<String, String> VIDEO_CONTENT_TYPES = Map.of("video/mp4", "mp4");

    private ComplaintAttachmentContentTypes() {
    }

    /**
     * Phan mo rong tuong ung voi (fileType, contentType da chuan hoa qua
     * ImageContentTypes.normalize), null neu khong nam trong whitelist cua dung loai do.
     */
    public static String extensionFor(AttachmentFileType fileType, String normalizedContentType) {
        return switch (fileType) {
            case IMAGE -> ImageContentTypes.extensionFor(normalizedContentType);
            case VIDEO -> VIDEO_CONTENT_TYPES.get(normalizedContentType);
        };
    }
}
