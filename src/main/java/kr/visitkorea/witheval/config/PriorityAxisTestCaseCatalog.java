package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;

/**
 * 운영 데이터원 우선순위 표 기준 주제축별 요약 30건(5축·총 150건).
 * 질문은 메뉴·경로 유도 없이 일반 통계·데이터 니즈 표현 — 답변이 우선순위에 맞게 데이터원을 안내하는지 검증.
 */
public final class PriorityAxisTestCaseCatalog {

    private PriorityAxisTestCaseCatalog() {}

    /** 축별 요약 문항 수 */
    public static final int CASES_PER_AXIS = 30;

    /** 5축 × 30건 */
    public static final int TOTAL_SUMMARY_CASES = CASES_PER_AXIS * 5;

    /** 원본 풀 크기(샘플링 전) */
    static final int FULL_POOL_SIZE = 100;

    public record AxisSetDefinition(TopicAxis axis, String setName, String setDescription) {}

    public static final List<AxisSetDefinition> AXIS_SETS =
            List.of(
                    new AxisSetDefinition(
                            TopicAxis.DOMESTIC,
                            "데이터원 우선순위 · 내국인 30건",
                            "v2.5 요약 — 내국인 30건 (일반 질문, 답변 데이터원 우선순위 검증)"),
                    new AxisSetDefinition(
                            TopicAxis.FOREIGN,
                            "데이터원 우선순위 · 외국인 30건",
                            "v2.5 요약 — 외국인 30건 (일반 질문, 답변 우선순위 검증)"),
                    new AxisSetDefinition(
                            TopicAxis.SPENDING,
                            "데이터원 우선순위 · 소비 30건",
                            "v2.5 요약 — 소비 30건 (일반 질문, 신용카드 우선 응답)"),
                    new AxisSetDefinition(
                            TopicAxis.MICE,
                            "데이터원 우선순위 · MICE 30건",
                            "v2.5 요약 — MICE 30건 (일반 질문, 국제회의 우선 응답)"),
                    new AxisSetDefinition(
                            TopicAxis.LODGING,
                            "데이터원 우선순위 · 숙박 30건",
                            "v2.5 요약 — 숙박 30건 (일반 질문, 온다 우선 응답)"));

    /** @deprecated DB 비활성화용 이전 100건 세트명 */
    public static final String[] RETIRED_100_CASE_SET_NAMES = {
        "데이터원 우선순위 · 내국인 100건",
        "데이터원 우선순위 · 외국인 100건",
        "데이터원 우선순위 · 소비 100건",
        "데이터원 우선순위 · MICE 100건",
        "데이터원 우선순위 · 숙박 100건"
    };

    private static final String[] REGIONS = {
        "서울", "부산", "제주", "경기", "인천", "대구", "광주", "대전", "울산", "세종",
        "강원", "충북", "충남", "전북", "전남", "경북", "경남", "서울 종로구", "부산 해운대구", "제주 서귀포시",
        "경기 수원시", "인천 연수구", "강원 춘천시", "전북 전주시", "경북 경주시"
    };

    private static final String[] PERIODS = {
        "2025-01~2025-06",
        "2024-07~2024-12",
        "2025-03~2025-09",
        "2025-01~2025-12",
        "2024-10~2025-03",
        "2025-04~2025-11",
        "2025-02~2025-08",
        "2025-07~2025-12",
        "2024-01~2024-12",
        "2025-01~2026-03",
    };

    public static List<DatalabTestCaseCatalog.Row> forAxis(TopicAxis axis) {
        List<DatalabTestCaseCatalog.Row> rows = new ArrayList<>(CASES_PER_AXIS);
        for (int slot = 0; slot < CASES_PER_AXIS; slot++) {
            int i = slot * FULL_POOL_SIZE / CASES_PER_AXIS;
            String region = REGIONS[i % REGIONS.length];
            String period = PERIODS[i % PERIODS.length];
            int variant = i % 5;
            int expectedRank = expectedRankFor(axis, variant);
            String question = composeQuestion(axis, region, period, variant, i);
            if (question.length() > 100) {
                question = question.substring(0, 97) + "...";
            }
            assertNaturalQuestionTone(question);
            String periodForExpectation = periodOnlyIfMentionedInQuestion(question, period);
            rows.add(
                    PriorityAxisReferenceBuilder.build(
                            axis, expectedRank, question, region, periodForExpectation, null));
        }
        if (rows.size() != CASES_PER_AXIS) {
            throw new IllegalStateException("Expected " + CASES_PER_AXIS + " for " + axis + ", got " + rows.size());
        }
        for (DatalabTestCaseCatalog.Row row : rows) {
            assertPeriodAlignedWithQuestion(row);
            DatalabReferencePriorityVerifier.verifyOrThrow(row);
        }
        return rows.stream().map(DatalabTestCaseReferenceEnricher::enrichPreservingReference).toList();
    }

    public static AxisSetDefinition definitionFor(TopicAxis axis) {
        return AXIS_SETS.stream()
                .filter(d -> d.axis() == axis)
                .findFirst()
                .orElseThrow();
    }

    private static int expectedRankFor(TopicAxis axis, int variant) {
        return switch (axis) {
            case DOMESTIC -> switch (variant) {
                case 2 -> 2;
                case 3 -> 3;
                default -> 1;
            };
            case FOREIGN -> switch (variant) {
                case 2 -> 2;
                case 3 -> 3;
                case 4 -> 5;
                default -> 1;
            };
            case SPENDING -> 1;
            case MICE -> variant == 1 ? 2 : (variant == 2 ? 3 : 1);
            case LODGING -> switch (variant) {
                case 1 -> 2;
                case 2 -> 3;
                default -> 1;
            };
            case OTHER -> 1;
        };
    }

    /** 질문에 없는 기간은 기대값·참조 답변에 넣지 않음 (우선순위 세트는 데이터원 판별이 목적). */
    static String periodOnlyIfMentionedInQuestion(String question, String period) {
        if (period == null || period.isBlank() || question == null) {
            return null;
        }
        return question.contains(period) ? period : null;
    }

    static void assertPeriodAlignedWithQuestion(DatalabTestCaseCatalog.Row row) {
        boolean hasPeriodInQuestion =
                row.question() != null
                        && row.period() != null
                        && !row.period().isBlank()
                        && row.question().contains(row.period());
        boolean hasPeriodMeta = row.period() != null && !row.period().isBlank();
        if (hasPeriodMeta && !hasPeriodInQuestion) {
            throw new IllegalStateException(
                    "Priority row period must appear in question: period="
                            + row.period()
                            + " question="
                            + row.question());
        }
        if (!hasPeriodMeta
                && row.referenceAnswer() != null
                && row.referenceAnswer().contains("기간 「")) {
            throw new IllegalStateException(
                    "Priority reference must not pin period when question omits it: " + row.question());
        }
    }

    /** 메뉴 안내·경로 질문이 아닌지 카탈로그 생성 시 검사 */
    static void assertNaturalQuestionTone(String question) {
        String q = question.toLowerCase();
        String[] forbidden = {
            "메뉴", "경로", "gnb", "어디서", "어디에", "화면", "탭 ", "들어가", "클릭",
            "데이터원 우선", "우선순위 알려", "추천 순서", "조회 경로", "메뉴 안내"
        };
        for (String f : forbidden) {
            if (q.contains(f)) {
                throw new IllegalStateException("Priority question must not be menu-guidance tone: " + question);
            }
        }
    }

    private static String composeQuestion(
            TopicAxis axis, String region, String period, int variant, int index) {
        String p = period.replace("~", "~");
        return switch (axis) {
            case DOMESTIC ->
                    switch (variant) {
                        case 0 -> region + " " + p + " 내국인 여행·방문 규모가 궁금해";
                        case 1 -> region + " 내국인 관광객 수준과 추이를 파악하려고 해";
                        case 2 -> region + " " + p + " 통신 빅데이터로 내국인 방문 규모 볼 수 있을까";
                        case 3 -> region + " 내비 검색으로 내국인 관광 수요가 보이나";
                        default -> region + " 내국인 여행 실태는 국민여행조사로 보는 게 맞아?";
                    };
            case FOREIGN ->
                    switch (variant) {
                        case 0 -> region + " " + p + " 외국인·외래 관광객 규모 알고 싶어";
                        case 1 -> region + "에 외국인 관광객이 얼마나 왔는지 궁금해";
                        case 2 -> region + " " + p + " SKT 통신으로 외국인 방문 추정 가능해?";
                        case 3 -> region + " 외국인 관광지 관심도를 내비 데이터로 볼 수 있나";
                        default -> region + " 잠재 방한 여행 수요는 어떤 조사로 봐 " + p;
                    };
            case SPENDING ->
                    switch (variant) {
                        case 0 -> region + " " + p + " 관광 소비·지출 규모가 얼마나 돼?";
                        case 1 -> region + " 관광총소비 수준 알려줘";
                        case 2 -> region + " " + p + " 지역 관광지출 추이 보고 싶어";
                        case 3 -> region + " 외국인 관광 소비도 카드 통계에 잡혀 " + p + "?";
                        default -> region + " 관광 소비액 " + p + " 비교 자료 있어?";
                    };
            case MICE ->
                    switch (variant) {
                        case 0 -> region + " 기준 국내 국제회의·MICE 규모 통계가 궁금해";
                        case 1 -> region + " MICE 산업 규모는 산업통계 조사로 볼 수 있나";
                        case 2 -> "MICE 행사 참가자 특성 조사 결과 " + p + " 알고 싶어";
                        case 3 -> region + " 회의·컨벤션 산업 현황 파악하려고 해";
                        default -> "국제회의 통계랑 MICE 산업통계 차이가 뭐야 " + region;
                    };
            case LODGING ->
                    switch (variant) {
                        case 0 -> region + " " + p + " 숙박·체류 수요가 어느 정도인지 보고 싶어";
                        case 1 -> region + " 이동통신 숙박 방문지표로 수요 추정할 수 있어?";
                        case 2 -> region + " 숙박업체·객실 수 인허가 기준 현황이 궁금해";
                        case 3 -> region + " " + p + " 숙박 시장 규모 파악하려면 뭐 봐야 해";
                        default -> region + " 숙박 관련 통계 종류 알려줘";
                    };
            case OTHER -> region + " 관광 데이터";
        };
    }
}