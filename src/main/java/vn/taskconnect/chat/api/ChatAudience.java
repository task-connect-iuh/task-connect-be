package vn.taskconnect.chat.api;

/**
 * Ai duoc thay 1 SYSTEM message trong kenh chat. Mac dinh (cac overload khong truyen audience) la
 * {@link #BOTH} - giu nguyen hanh vi cu. POSTER/TASKER dung cho tin chi co nghia voi 1 ben (vd
 * "Bạn cần tự nộp phí nền tảng…" chi Tasker thay), nho do copy duoc xung "ban" ma khong gay nham
 * cho ben con lai (xem ChatSystemMessages).
 */
public enum ChatAudience {
    BOTH,
    POSTER,
    TASKER
}
