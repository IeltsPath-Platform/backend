package com.ieltspath.notification.application;

import com.ieltspath.events.community.CommunityEventTypes;

/** Single source of truth for Vietnamese notification titles and bodies shared by inbox records and push messages. */
public record NotificationCopy(String title, String body) {
    private static final NotificationCopy DEFAULT = new NotificationCopy("IELTSPath", "Bạn có thông báo mới trên IELTSPath.");

    public static NotificationCopy forEventType(String eventType) {
        if (eventType == null) return DEFAULT;
        return switch (eventType) {
            case CommunityEventTypes.POST_REACTED -> new NotificationCopy("IELTSPath", "Có người vừa bày tỏ cảm xúc về bài viết của bạn.");
            case CommunityEventTypes.POST_COMMENTED -> new NotificationCopy("IELTSPath", "Có người vừa bình luận về bài viết của bạn.");
            case CommunityEventTypes.COMMENT_REPLIED -> new NotificationCopy("IELTSPath", "Có người vừa trả lời bình luận của bạn.");
            case CommunityEventTypes.COMMENT_MENTIONED -> new NotificationCopy("IELTSPath", "Có người vừa nhắc đến bạn trong một bình luận.");
            case CommunityEventTypes.USER_FOLLOWED -> new NotificationCopy("IELTSPath", "Bạn có một người theo dõi mới.");
            case NotificationEventTypes.GRADING_COMPLETED -> new NotificationCopy("Bài của bạn đã được chấm", "Giám khảo đã chấm xong, mở IELTSPath để xem điểm và nhận xét.");
            case NotificationEventTypes.RESULT_READY -> new NotificationCopy("Đã có kết quả bài thi", "Kết quả bài thi của bạn đã sẵn sàng.");
            case NotificationEventTypes.GRADING_OVERDUE -> new NotificationCopy("Bài chấm đang chậm", "Bài làm đang được chấm chậm hơn dự kiến.");
            case NotificationEventTypes.GRADING_CANCELLED -> new NotificationCopy("Yêu cầu chấm đã bị hủy", "Chưa có giáo viên chấm xong. Phí chấm bài (điểm hoặc lượt chấm) đã được hoàn lại cho bạn.");
            case NotificationEventTypes.GRADING_REQUESTED -> new NotificationCopy("Có bài mới cần chấm", "Một bài làm vừa được giao cho bạn chấm.");
            case NotificationEventTypes.GRADING_DUE_SOON -> new NotificationCopy("Bài chấm sắp đến hạn", "Một bài bạn đang chấm sắp hết hạn.");
            case NotificationEventTypes.SUBSCRIPTION_GRANTED -> new NotificationCopy("Gói học đã được kích hoạt", "Bạn đã có quyền truy cập nội dung của gói vừa kích hoạt.");
            case NotificationEventTypes.SUBSCRIPTION_EXPIRY_NOTICE -> new NotificationCopy("Gói học sắp hết hạn", "Gia hạn để không bị gián đoạn việc học.");
            case NotificationEventTypes.VOCABULARY_REVIEW_DUE -> new NotificationCopy("Đến giờ ôn từ vựng", "Bạn có từ vựng cần ôn hôm nay. Ôn ngay để nhớ lâu hơn.");
            case NotificationEventTypes.AI_RESULT_REPORT_RESOLVED -> new NotificationCopy("Giáo viên đã phản hồi báo cáo kết quả AI", "Mở IELTSPath để xem phản hồi của giáo viên.");
            default -> DEFAULT;
        };
    }
}
