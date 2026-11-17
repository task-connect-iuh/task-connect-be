package vn.taskconnect.matching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import vn.taskconnect.ai.api.AiFacade;
import vn.taskconnect.matching.infrastructure.MatchingProperties;
import vn.taskconnect.matching.repository.TaskEmbeddingCacheRepository;
import vn.taskconnect.matching.repository.TaskerProfileEmbeddingRepository;
import vn.taskconnect.support.PaperDataCsv;
import vn.taskconnect.task.api.TaskFacade;
import vn.taskconnect.task.api.TaskStatus;
import vn.taskconnect.task.api.dto.TaskSummary;
import vn.taskconnect.user.api.KycStatus;
import vn.taskconnect.user.api.SkillVerificationStatus;
import vn.taskconnect.user.api.UserFacade;
import vn.taskconnect.user.api.dto.TaskerMatchCandidateSummary;

/**
 * Do hanh vi cong thuc cham diem cua {@link TaskerMatchingService}: diem cau truc thay doi the
 * nao theo khoang cach va so nam kinh nghiem, va trong so ngu nghia lambda anh huong the nao den
 * THU TU xep hang.
 *
 * <p>Trong so dung o day lay dung gia tri dang chay trong application.yml (0,47 khoang cach /
 * 0,20 kinh nghiem / 0,33 lich ranh, lambda = 0,30). Embedding duoc stub bang vector co cosine
 * biet truoc nen khong goi Gemini.
 *
 * <p><b>Pham vi cua phep do.</b> Day la phep do HANH VI CUA CONG THUC tren dau vao dung san,
 * KHONG phai danh gia chat luong goi y tren du lieu nguoi dung that. Ket luan rut ra duoc chi la
 * "cong thuc phan ung nhu the nay khi tham so doi", khong phai "goi y dung hay sai". Nam ho so
 * Tasker trong phep quet lambda la du lieu dung san, co y chon diem ngu nghia nguoc chieu voi
 * diem cau truc de thay ro diem giao - khong dai dien cho phan bo thuc te.
 */
class TaskerMatchingScoreTest {

    private static final int EMBEDDING_DIMENSION = 16;
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Instant NOW = Instant.parse("2026-11-15T03:00:00Z");
    /** Thoi diem hen cua Task: 09:00 gio Viet Nam, dung de khop khung gio ranh cua Tasker. */
    private static final Instant SCHEDULED_AT = Instant.parse("2026-11-16T02:00:00Z");
    private static final UUID TASK_ID = UUID.randomUUID();
    private static final UUID POSTER_ID = UUID.randomUUID();
    private static final UUID CATEGORY_ID = UUID.randomUUID();
    private static final BigDecimal TASK_LAT = new BigDecimal("10.776900");
    private static final BigDecimal TASK_LNG = new BigDecimal("106.700900");
    /** So km tuong ung mot do vi do tren kinh tuyen - dung de dat Tasker cach Task mot khoang cho truoc. */
    private static final double KM_PER_LATITUDE_DEGREE = 111.195;
    private static final int PREFERRED_RADIUS_KM = 20;

    private final TaskFacade taskFacade = mock(TaskFacade.class);
    private final TaskEmbeddingCacheRepository taskEmbeddingCacheRepository =
            mock(TaskEmbeddingCacheRepository.class);
    private final TaskerProfileEmbeddingRepository taskerProfileEmbeddingRepository =
            mock(TaskerProfileEmbeddingRepository.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void should_recordStructuredScoreByDistance_when_distanceVariesFromZeroToThirtyKm() {
        // Giu kinh nghiem = 0 nam va khong khai bao lich (diem lich = 0,5) de chi con khoang cach
        // thay doi. Dung expand = true de ung vien ngoai ban kinh uu tien khong bi loc bo, nho vay
        // quet duoc ca phan sau khi diem khoang cach da ve 0.
        List<String> rows = new ArrayList<>();
        for (int km = 0; km <= 30; km++) {
            UserFacade userFacade = mock(UserFacade.class);
            TaskerMatchCandidateSummary candidate = candidate("Bio-D" + km, km, 0, Availability.NONE);
            when(userFacade.findMatchCandidates(CATEGORY_ID)).thenReturn(List.of(candidate));
            // Embedding tra rong de tat buoc rerank ngu nghia - finalScore bang dung structuredScore.
            TaskerMatchingService service = service(userFacade, emptyAiFacade(), 0.30);

            List<RankedCandidate> ranked = service.rankCandidates(TASK_ID, POSTER_ID, true);
            assertThat(ranked).hasSize(1);
            rows.add(String.format("%d,%.4f,%.4f", km, ranked.get(0).distanceKm(),
                    ranked.get(0).structuredScore()));
        }
        PaperDataCsv.write("matching-distance-curve.csv", "target_km,measured_km,structured_score", rows);

        // Diem khoang cach bi chan duoi o 0 khi vuot ban kinh, nen tu 20km tro ra diem cau truc
        // khong doi nua: chi con phan kinh nghiem (0) va lich ranh (0,33 * 0,5 = 0,165).
        double atTwentyKm = scoreAt(rows, 20);
        double atThirtyKm = scoreAt(rows, 30);
        assertThat(atTwentyKm).isEqualTo(atThirtyKm, org.assertj.core.api.Assertions.within(1e-4));
        assertThat(atThirtyKm).isEqualTo(0.165, org.assertj.core.api.Assertions.within(1e-3));
    }

    @Test
    void should_recordStructuredScoreByExperience_when_experienceVariesFromZeroToTenYears() {
        // Giu khoang cach = 0 km va khong khai bao lich, chi doi so nam kinh nghiem.
        List<String> rows = new ArrayList<>();
        for (int years = 0; years <= 10; years++) {
            UserFacade userFacade = mock(UserFacade.class);
            TaskerMatchCandidateSummary candidate = candidate("Bio-E" + years, 0, years, Availability.NONE);
            when(userFacade.findMatchCandidates(CATEGORY_ID)).thenReturn(List.of(candidate));
            TaskerMatchingService service = service(userFacade, emptyAiFacade(), 0.30);

            List<RankedCandidate> ranked = service.rankCandidates(TASK_ID, POSTER_ID, false);
            assertThat(ranked).hasSize(1);
            rows.add(String.format("%d,%.4f", years, ranked.get(0).structuredScore()));
        }
        PaperDataCsv.write("matching-experience-curve.csv", "years,structured_score", rows);

        // Diem kinh nghiem bi chan tren o 5 nam, nen 5 nam va 10 nam cho cung mot diem.
        assertThat(scoreAt(rows, 5)).isEqualTo(scoreAt(rows, 10),
                org.assertj.core.api.Assertions.within(1e-4));
        // Va 0 nam phai thuc su thap hon 5 nam - neu bang nhau thi tieu chi kinh nghiem vo nghia.
        assertThat(scoreAt(rows, 0)).isLessThan(scoreAt(rows, 5));
    }

    @Test
    void should_recordRankOrderBySemanticWeight_when_lambdaVariesFromZeroToOne() {
        List<String> rows = new ArrayList<>();
        for (int step = 0; step <= 20; step++) {
            double lambda = step / 20.0;
            UserFacade userFacade = mock(UserFacade.class);
            when(userFacade.findMatchCandidates(CATEGORY_ID)).thenReturn(sweepCandidates());
            TaskerMatchingService service = service(userFacade, sweepAiFacade(), lambda);

            List<RankedCandidate> ranked = service.rankCandidates(TASK_ID, POSTER_ID, false);
            assertThat(ranked).hasSize(SWEEP_PROFILES.size());

            Map<UUID, Double> finalScoreByAccount = new LinkedHashMap<>();
            for (RankedCandidate candidate : ranked) {
                finalScoreByAccount.put(candidate.accountId(), candidate.finalScore());
            }
            StringBuilder row = new StringBuilder(String.format("%.2f", lambda));
            for (SweepProfile profile : SWEEP_PROFILES) {
                row.append(String.format(",%.4f", finalScoreByAccount.get(profile.accountId())));
            }
            row.append(',').append(labelOf(ranked.get(0).accountId()));
            rows.add(row.toString());
        }
        String header = "lambda," + String.join(",",
                SWEEP_PROFILES.stream().map(SweepProfile::label).toList()) + ",top1";
        PaperDataCsv.write("matching-lambda-sweep.csv", header, rows);

        // Ghi nhan hai dau moc: khi bo hoan toan ngu nghia (lambda = 0) thu tu do diem cau truc
        // quyet dinh; o lambda = 0,30 dang dung, ung vien dung dau da khac. Day la ket qua do
        // duoc tren bo dau vao dung san o tren, khong phai ket luan ve chat luong goi y.
        assertThat(rows.get(0)).endsWith(",T1");
        assertThat(rows.stream().filter(r -> r.startsWith("0.30")).findFirst()).isPresent();
    }

    @Test
    void should_countRepeatedCandidateLookups_when_rerankingTopCandidates() {
        // Buoc rerank goi lai UserFacade.findMatchCandidates() cho TUNG ung vien de lay bio, trong
        // khi danh sach da duoc doc mot lan o buoc loc. Test nay chi dem lai so lan doc that su,
        // de con so nay duoc ghi lai thay vi chi suy luan tu doc code.
        AtomicInteger lookups = new AtomicInteger();
        UserFacade userFacade = mock(UserFacade.class);
        when(userFacade.findMatchCandidates(CATEGORY_ID)).thenAnswer(invocation -> {
            lookups.incrementAndGet();
            return sweepCandidates();
        });
        TaskerMatchingService service = service(userFacade, sweepAiFacade(), 0.30);

        List<RankedCandidate> ranked = service.rankCandidates(TASK_ID, POSTER_ID, false);

        assertThat(ranked).hasSize(SWEEP_PROFILES.size());
        assertThat(lookups.get()).isEqualTo(1 + SWEEP_PROFILES.size());
        PaperDataCsv.write("matching-candidate-lookups.csv", "candidates,facade_calls",
                List.of(SWEEP_PROFILES.size() + "," + lookups.get()));
    }

    // =================================================================================
    //  Du lieu dung san cho phep quet lambda
    // =================================================================================

    /**
     * Nam ho so Tasker dung san. Diem ngu nghia duoc chon NGUOC CHIEU voi diem cau truc (nguoi
     * gan nhat co diem ngu nghia thap nhat) de phep quet lambda the hien ro diem giao - day la
     * dau vao thu nghiem, khong phai phan bo thuc te.
     */
    private static final List<SweepProfile> SWEEP_PROFILES = List.of(
            new SweepProfile(UUID.randomUUID(), "T1", 2, 5, Availability.MATCHING, 0.30),
            new SweepProfile(UUID.randomUUID(), "T2", 8, 3, Availability.MATCHING, 0.85),
            new SweepProfile(UUID.randomUUID(), "T3", 15, 5, Availability.NONE, 0.55),
            new SweepProfile(UUID.randomUUID(), "T4", 5, 1, Availability.MISMATCHING, 0.95),
            new SweepProfile(UUID.randomUUID(), "T5", 18, 4, Availability.MATCHING, 0.40));

    /** Dung danh sach ung vien cho phep quet lambda tu {@link #SWEEP_PROFILES}. */
    private List<TaskerMatchCandidateSummary> sweepCandidates() {
        List<TaskerMatchCandidateSummary> candidates = new ArrayList<>();
        for (SweepProfile profile : SWEEP_PROFILES) {
            candidates.add(new TaskerMatchCandidateSummary(profile.accountId(), CATEGORY_ID,
                    SkillVerificationStatus.VERIFIED, KycStatus.VERIFIED, profile.years(),
                    latitudeAtDistance(profile.km()), TASK_LNG, PREFERRED_RADIUS_KM,
                    "Bio " + profile.label(), slotsFor(profile.availability()), true));
        }
        return candidates;
    }

    /**
     * {@link AiFacade} gia lap cho phep quet lambda: van ban cua Task tra ve vector truc, con bio
     * cua tung Tasker tra ve vector co cosine dung bang diem ngu nghia da khai bao.
     */
    private AiFacade sweepAiFacade() {
        Map<String, float[]> vectorByText = new LinkedHashMap<>();
        vectorByText.put(taskText(), PaperDataCsv.axisVector(EMBEDDING_DIMENSION));
        for (int i = 0; i < SWEEP_PROFILES.size(); i++) {
            SweepProfile profile = SWEEP_PROFILES.get(i);
            vectorByText.put("Bio " + profile.label(),
                    PaperDataCsv.vectorWithCosine(profile.semantic(), i + 1, EMBEDDING_DIMENSION));
        }
        AiFacade aiFacade = mock(AiFacade.class);
        when(aiFacade.embed(any())).thenAnswer(invocation -> {
            float[] vector = vectorByText.get(invocation.getArgument(0, String.class));
            return vector == null ? Optional.empty() : Optional.of(vector);
        });
        return aiFacade;
    }

    /** {@link AiFacade} luon tra rong - dung de tat buoc rerank ngu nghia trong hai phep quet dau. */
    private AiFacade emptyAiFacade() {
        AiFacade aiFacade = mock(AiFacade.class);
        when(aiFacade.embed(any())).thenReturn(Optional.empty());
        return aiFacade;
    }

    // =================================================================================
    //  Tien ich dung chung
    // =================================================================================

    /** Dung service voi UserFacade/AiFacade cho truoc va trong so ngu nghia lambda cho truoc. */
    private TaskerMatchingService service(UserFacade userFacade, AiFacade aiFacade, double lambda) {
        when(taskFacade.findTask(TASK_ID)).thenReturn(Optional.of(new TaskSummary(TASK_ID, POSTER_ID,
                CATEGORY_ID, TaskStatus.OPEN, "Sua may lanh khong lanh", "May lanh chay nhung khong ra hoi lanh.",
                "Quan 1, TP.HCM", TASK_LAT, TASK_LNG, 500_000L, SCHEDULED_AT)));
        when(taskEmbeddingCacheRepository.findById(TASK_ID)).thenReturn(Optional.empty());
        when(taskerProfileEmbeddingRepository.findByAccountIdAndCategoryId(any(), any()))
                .thenReturn(Optional.empty());
        MatchingProperties properties = new MatchingProperties(
                new MatchingProperties.Weights(0.47, 0.20, 0.33, lambda), 50);
        return new TaskerMatchingService(taskFacade, userFacade, aiFacade, taskEmbeddingCacheRepository,
                taskerProfileEmbeddingRepository, properties, objectMapper, clock);
    }

    /** Van ban Task dung de embed - phai ghep giong cach TaskerMatchingService ghep (title + ". " + description). */
    private String taskText() {
        return "Sua may lanh khong lanh. May lanh chay nhung khong ra hoi lanh.";
    }

    /** Mot ung vien don le dung cho hai phep quet khoang cach/kinh nghiem. */
    private TaskerMatchCandidateSummary candidate(String bio, int km, int years, Availability availability) {
        return new TaskerMatchCandidateSummary(UUID.randomUUID(), CATEGORY_ID,
                SkillVerificationStatus.VERIFIED, KycStatus.VERIFIED, years,
                latitudeAtDistance(km), TASK_LNG, PREFERRED_RADIUS_KM, bio, slotsFor(availability), true);
    }

    /** Vi do cua mot diem cach dia diem Task dung {@code km} km theo huong bac. */
    private BigDecimal latitudeAtDistance(int km) {
        return TASK_LAT.add(BigDecimal.valueOf(km / KM_PER_LATITUDE_DEGREE));
    }

    /**
     * Khung gio ranh tuong ung voi tung tinh huong lich: khop dung thu/gio cua SCHEDULED_AT, co
     * khai bao nhung lech gio, hoac khong khai bao gi (khi do service tra ve null - khong du du
     * lieu ket luan).
     */
    private List<TaskerMatchCandidateSummary.AvailabilitySlot> slotsFor(Availability availability) {
        int dayOfWeek = LocalDateTime.ofInstant(SCHEDULED_AT, APP_ZONE).getDayOfWeek().getValue();
        return switch (availability) {
            case MATCHING -> List.of(new TaskerMatchCandidateSummary.AvailabilitySlot(
                    dayOfWeek, LocalTime.of(8, 0), LocalTime.of(12, 0)));
            case MISMATCHING -> List.of(new TaskerMatchCandidateSummary.AvailabilitySlot(
                    dayOfWeek, LocalTime.of(14, 0), LocalTime.of(18, 0)));
            case NONE -> List.of();
        };
    }

    /** Doc lai diem cau truc tu dong CSV co cot dau bang {@code key} - tranh tinh lai cong thuc trong test. */
    private double scoreAt(List<String> rows, int key) {
        for (String row : rows) {
            String[] parts = row.split(",");
            if (Integer.parseInt(parts[0]) == key) {
                return Double.parseDouble(parts[parts.length - 1]);
            }
        }
        throw new IllegalArgumentException("Khong tim thay dong co khoa " + key);
    }

    /** Nhan cua mot ho so trong phep quet lambda, tra tu accountId. */
    private String labelOf(UUID accountId) {
        return SWEEP_PROFILES.stream()
                .filter(p -> p.accountId().equals(accountId))
                .map(SweepProfile::label)
                .findFirst()
                .orElseThrow();
    }

    /** Ba tinh huong khai bao lich ranh cua Tasker so voi thoi diem hen cua Task. */
    private enum Availability {
        MATCHING,
        MISMATCHING,
        NONE
    }

    /**
     * Mot ho so Tasker dung san cho phep quet lambda.
     *
     * @param accountId id tai khoan
     * @param label nhan ngan de nhan dien trong CSV
     * @param km khoang cach tu dia diem Task, don vi km
     * @param years so nam kinh nghiem tu khai
     * @param availability tinh huong khai bao lich ranh
     * @param semantic cosine similarity giua bio va mo ta Task, dat truoc de ket qua tat dinh
     */
    private record SweepProfile(UUID accountId, String label, int km, int years, Availability availability,
            double semantic) {
    }
}
