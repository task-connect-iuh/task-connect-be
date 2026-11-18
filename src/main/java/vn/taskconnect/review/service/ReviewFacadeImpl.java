package vn.taskconnect.review.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.taskconnect.booking.api.BookingFacade;
import vn.taskconnect.booking.api.BookingStatus;
import vn.taskconnect.booking.api.dto.BookingSummary;
import vn.taskconnect.chat.api.ChatFacade;
import vn.taskconnect.chat.api.ChatSystemMessages;
import vn.taskconnect.common.exception.BusinessException;
import vn.taskconnect.common.exception.ErrorCode;
import vn.taskconnect.review.api.ReputationRole;
import vn.taskconnect.review.api.ReviewFacade;
import vn.taskconnect.review.api.ReviewVisibilityStatus;
import vn.taskconnect.review.api.dto.ReputationView;
import vn.taskconnect.review.api.dto.ReviewPairView;
import vn.taskconnect.review.api.dto.ReviewView;
import vn.taskconnect.review.api.event.ReviewSubmittedEvent;
import vn.taskconnect.review.entity.Review;
import vn.taskconnect.review.infrastructure.ReviewRealtimePublisher;
import vn.taskconnect.review.repository.ReviewRepository;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.UserProfileSummary;

/**
 * Trien khai duy nhat cua ReviewFacade - khong module nao khac trong review duoc implements
 * interface nay. Phu thuoc BookingFacade (Review -> Booking, dong bo - CHUA duoc liet ke trong
 * 10-module-boundary.md truoc dot nay, bo sung cung luc) de biet posterId/taskerId/status cua
 * booking gan voi 1 application, va ChatFacade (Review -> Chat, dong bo, da cho phep san) de
 * gui SYSTEM message - KHAC BookingFacadeImpl, o day AN TOAN inject truc tiep ChatFacade vi
 * khong co chieu nguoc lai (Chat khong phu thuoc ReviewFacade, xem Javadoc
 * BookingFacadeImpl ve ly do phai tranh lam vay o do). Tu 2026-10-07 them ReviewRealtimePublisher
 * (ha tang ky thuat trong chinh module nay, khong phai Facade) de ben da gui truoc do tu cap
 * nhat khi danh gia vua duoc CONG KHAI, khong can tai lai trang. Tu 2026-10-14 (quyet dinh nguoi
 * dung) BookingFacade con duoc dung de dong Task (closeTaskAfterReviews(), Booking tu goi tiep
 * TaskFacade.closeTask()) ngay khi ca hai ben vua cong khai danh gia - KHONG them canh module
 * moi (Review van chi goi Booking, khong goi thang Task, xem 10-module-boundary.md). Tu V65
 * (tach tag nhanh khoi comment tu do, yeu cau nguoi dung) them ObjectMapper (bean co san cua
 * Spring, khong phai infrastructure rieng) de (de)serialize cot tags (TEXT luu JSON array) -
 * cung quy uoc voi TaskerMatchingService.toJson()/fromJson() cho vector embedding.
 */
@Service
class ReviewFacadeImpl implements ReviewFacade {

    private static final Logger log = LoggerFactory.getLogger(ReviewFacadeImpl.class);

    private final ReviewRepository reviewRepository;
    private final BookingFacade bookingFacade;
    private final ChatFacade chatFacade;
    private final UserFacade userFacade;
    private final ReviewRealtimePublisher realtimePublisher;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    ReviewFacadeImpl(ReviewRepository reviewRepository, BookingFacade bookingFacade, ChatFacade chatFacade,
            UserFacade userFacade, ReviewRealtimePublisher realtimePublisher, ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.reviewRepository = reviewRepository;
        this.bookingFacade = bookingFacade;
        this.chatFacade = chatFacade;
        this.userFacade = userFacade;
        this.realtimePublisher = realtimePublisher;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Gui 1 danh gia - xem Javadoc ReviewFacade.submit(). Sau khi luu, kiem tra ben kia
     * (revieweeId) da gui danh gia cho application nay chua - neu co, publish() CA HAI trong
     * cung transaction (dung tinh than "cong khai cung luc", xem Javadoc ReviewVisibilityStatus).
     * Gui SYSTEM message tuong ung qua Chat NGAY sau, KHONG lo diem so/noi dung khi chua publish.
     */
    @Override
    @Transactional
    public ReviewView submit(UUID applicationId, UUID reviewerAccountId, int score, String comment,
            List<String> tags) {
        BookingSummary booking = requireCompletedBookingForParty(applicationId, reviewerAccountId);
        // Khoa danh gia cho toi khi thanh toan THAT da xong (bao cao nguoi dung 2026-11-10) -
        // tranh buoc "Thanh toan" va "Danh gia" tick cung luc o FE (truoc day Booking COMPLETED
        // la du dieu kien, trong khi payout cho Tasker/nop phi nen tang co the con dang xu ly bat
        // dong bo qua PayOS). Xem Javadoc BookingFacade.isSettlementComplete().
        if (!bookingFacade.isSettlementComplete(applicationId)) {
            throw new BusinessException(ErrorCode.SETTLEMENT_NOT_COMPLETE);
        }
        UUID revieweeId = booking.posterId().equals(reviewerAccountId) ? booking.taskerId() : booking.posterId();

        Instant now = clock.instant();
        // Het cua so danh gia (2026-11-09) - chan TRUOC ALREADY_REVIEWED de nguoi da gui van thay ly do het han ro rang.
        if (isWindowClosed(booking, now)) {
            throw new BusinessException(ErrorCode.REVIEW_WINDOW_EXPIRED);
        }
        if (reviewRepository.findByApplicationIdAndReviewerId(applicationId, reviewerAccountId).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_REVIEWED);
        }

        // Vai tro cua nguoi DUOC danh gia trong giao dich nay (V108): trung tasker cua booking thi la TASKER, con lai POSTER.
        ReputationRole revieweeRole = revieweeId.equals(booking.taskerId()) ? ReputationRole.TASKER : ReputationRole.POSTER;
        Review review = Review.submit(UUID.randomUUID(), applicationId, reviewerAccountId, revieweeId, revieweeRole,
                score, comment, toTagsJson(tags), now);
        // PHAI gan lai ket qua save() vao "review" (2026-10-14, bugfix) - Review tu gan id qua
        // UUID.randomUUID() TRUOC khi goi save(), nen Spring Data JPA (isNew() mac dinh chi kiem
        // tra @Id co null khong, Review khong implements Persistable) coi entity nay la "khong
        // moi" va goi entityManager.merge() thay vi persist(). merge() tra ve 1 BAN SAO QUAN LY
        // MOI, KHONG bien doi tuong "review" ban dau thanh managed - goi review.publish(now) o
        // duoi (nhanh counterpart.isPresent()) tren bien "review" cu se mat tac dung HOAN TOAN
        // (sua field tren 1 instance detached, khong bao gio flush xuong DB), trong khi
        // counterpart.get().publish(now) van dung vi counterpart la managed THAT (lay qua
        // findByApplicationIdAndReviewerId trong cung transaction). Hau qua phat hien qua kiem
        // tra truc tiep DB: danh gia cua NGUOI GUI SAU (ben kich hoat publish ca hai) luon ket
        // HIDDEN vinh vien du API tra ve JSON tuong nhu da PUBLISHED (field tren object detached
        // van doi trong bo nho) - lam dung ben kia (nguoi gui truoc) khong bao gio thay "theirs"
        // o GET /reviews, ket qua la hien thi 2 chieu bi lech giua 2 nguoi dung.
        review = reviewRepository.save(review);

        Optional<Review> counterpart = reviewRepository.findByApplicationIdAndReviewerId(applicationId, revieweeId);
        if (counterpart.isPresent()) {
            review.publish(now);
            counterpart.get().publish(now);
            // 2026-11-08 (yeu cau nguoi dung): ca hai da danh gia = cong viec dong, dong luon kenh chat
            // (chi xem lai, khong gui them) thay vi chi gui SYSTEM message nhu truoc.
            chatFacade.closeChannelIfExists(applicationId, ChatSystemMessages.REVIEWS_PUBLISHED);
            // Ca hai ben vua cong khai danh gia cung luc - dong Task luon (2026-10-14, quyet
            // dinh nguoi dung), xem Javadoc BookingFacade.closeTaskAfterReviews().
            bookingFacade.closeTaskAfterReviews(applicationId);
        } else {
            chatFacade.postSystemMessageIfOpen(applicationId,
                    ChatSystemMessages.reviewSubmittedAwaitingCounterpart(resolveDisplayName(reviewerAccountId)));
        }
        // Bao ben kia (du da gui truoc do hay chua) tu goi lai GET /reviews - quan trong nhat la
        // truong hop counterpart.isPresent(): ben do dang dung im o the "cho doi phuong", day la
        // cach DUY NHAT de ho biet danh gia vua cong khai ma khong can tai lai trang.
        realtimePublisher.publishReviewsUpdated(applicationId, now);
        // Bao revieweeId biet vua duoc danh gia (UC17, xem ADR-005) - ban than danh gia co the con
        // HIDDEN, xem Javadoc ReviewSubmittedEvent.
        eventPublisher.publishEvent(new ReviewSubmittedEvent(applicationId, reviewerAccountId, revieweeId));

        return toView(review);
    }

    /** Cap danh gia tu goc nhin 1 nguoi xem - xem Javadoc ReviewFacade.findForApplication(). */
    @Override
    @Transactional(readOnly = true)
    public ReviewPairView findForApplication(UUID applicationId, UUID viewerAccountId) {
        BookingSummary booking = requirePartyOfApplication(applicationId, viewerAccountId);
        List<Review> reviews = reviewRepository.findByApplicationId(applicationId);
        ReviewView mine = reviews.stream()
                .filter(r -> r.getReviewerId().equals(viewerAccountId))
                .findFirst()
                .map(this::toView)
                .orElse(null);
        ReviewView theirs = reviews.stream()
                .filter(r -> !r.getReviewerId().equals(viewerAccountId) && r.getVisibilityStatus() == ReviewVisibilityStatus.PUBLISHED)
                .findFirst()
                .map(this::toView)
                .orElse(null);
        return new ReviewPairView(mine, theirs, booking.reviewWindowEndsAt(), isWindowClosed(booking, clock.instant()));
    }

    /**
     * Diem uy tin = trung binh cong don gian cua so sao cac danh gia PUBLISHED ma tai khoan nhan duoc - xem Javadoc
     * ReviewFacade.getReputation(). Danh gia con HIDDEN KHONG duoc tinh (chua ai thay), nen diem chi doi khi danh
     * gia duoc cong khai (ca hai da gui hoac het cua so danh gia).
     */
    @Override
    @Transactional(readOnly = true)
    public ReputationView getReputation(UUID accountId, ReputationRole role) {
        ReviewRepository.ReputationAggregate aggregate = reviewRepository.aggregateByReviewee(accountId, role,
                ReviewVisibilityStatus.PUBLISHED);
        long count = aggregate.getReviewCount() == null ? 0L : aggregate.getReviewCount();
        if (count == 0 || aggregate.getAverageScore() == null) {
            return new ReputationView(accountId, role, null, 0L);
        }
        double average = BigDecimal.valueOf(aggregate.getAverageScore()).setScale(2, RoundingMode.HALF_UP).doubleValue();
        return new ReputationView(accountId, role, average, count);
    }

    /**
     * Cua so danh gia da dong chua (2026-11-09): booking co han chot (reviewWindowEndsAt khac null) va bay gio da
     * toi/qua han do. Tinh theo thoi gian thuc, KHONG doi job quet - nen submit() bi chan dung luc het han du job
     * chua chay toi booking nay.
     */
    private boolean isWindowClosed(BookingSummary booking, Instant now) {
        return booking.reviewWindowEndsAt() != null && !now.isBefore(booking.reviewWindowEndsAt());
    }

    /**
     * Booking gan voi application PHAI dang COMPLETED VA actingAccountId PHAI la Poster/Tasker
     * cua booking do - dung chung cho submit() (can ca 2 dieu kien) va requirePartyOfApplication()
     * (chi can dieu kien quyen, tai su dung booking da tim duoc).
     */
    private BookingSummary requireCompletedBookingForParty(UUID applicationId, UUID actingAccountId) {
        BookingSummary booking = requirePartyOfApplication(applicationId, actingAccountId);
        if (booking.status() != BookingStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.TASK_NOT_COMPLETED);
        }
        return booking;
    }

    /** Booking gan voi application PHAI ton tai VA actingAccountId PHAI la Poster/Tasker cua booking do. */
    private BookingSummary requirePartyOfApplication(UUID applicationId, UUID actingAccountId) {
        BookingSummary booking = bookingFacade.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TASK_NOT_COMPLETED));
        if (!booking.posterId().equals(actingAccountId) && !booking.taskerId().equals(actingAccountId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return booking;
    }

    /** Ten hien thi cua 1 tai khoan, null-an-toan neu khong tim duoc profile - dung cho SYSTEM message. */
    private String resolveDisplayName(UUID accountId) {
        return userFacade.findProfile(accountId).map(UserProfileSummary::fullName).orElse(null);
    }

    /** Anh xa entity Review sang DTO cong khai ReviewView. */
    private ReviewView toView(Review review) {
        return new ReviewView(review.getId(), review.getApplicationId(), review.getReviewerId(),
                review.getRevieweeId(), review.getScore(), review.getComment(), fromTagsJson(review.getTagsJson()),
                review.getVisibilityStatus(), review.getCreatedAt());
    }

    /** List<String> -> chuoi JSON de luu cot tags (TEXT) - null/rong deu luu null, khong luu "[]". */
    private String toTagsJson(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(tags);
        } catch (JsonProcessingException ex) {
            log.warn("Khong serialize duoc tags danh gia sang JSON: {}", ex.getMessage());
            return null;
        }
    }

    /** Chuoi JSON cot tags -> List<String> - null hoac loi parse (vd danh gia cu truoc V65) deu tra ve rong. */
    private List<String> fromTagsJson(String tagsJson) {
        if (tagsJson == null) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(tagsJson, objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (JsonProcessingException ex) {
            log.warn("Khong deserialize duoc tags danh gia tu JSON: {}", ex.getMessage());
            return Collections.emptyList();
        }
    }
}
