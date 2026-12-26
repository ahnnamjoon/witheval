package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.domain.TestCaseCategory;

/**
 * 동일 기간·지표·질문 형식에 지역만 다른 2건씩(50쌍, 총 100건) 데이터 다운로드 평가 세트.
 * 짝 문항 응답이 지역만 바뀐 동일 데이터셋인지 검증할 때 사용합니다.
 */
public final class DataDownloadRegionPairTestCaseCatalog {

    private DataDownloadRegionPairTestCaseCatalog() {}

    public static final int PAIR_COUNT = 50;

    public static final int EXPECTED_CASE_COUNT = PAIR_COUNT * 2;

    public static final String SET_NAME = "데이터 다운로드 지역쌍 평가 100건";

    public static final String SET_DESCRIPTION =
            "v1.5 — 동일 조회기간·지표 질문 50쌍(100건). 데이터 다운로드 요청 톤";

    private record PairDef(String regionA, String regionB, String period, String periodText, String metric, int phrasing) {}

    private static final String[] REGION_POOL_A = {
        "서울", "부산", "제주", "경기", "인천", "강원", "대구", "광주", "대전", "울산",
        "세종", "전북", "경북", "충남", "전남", "경남", "충북", "서울 종로구", "부산 해운대구", "제주 서귀포시",
        "경기 수원시", "인천 연수구", "강원 춘천시", "전북 전주시", "경북 경주시"
    };

    private static final String[] REGION_POOL_B = {
        "부산", "제주", "경기", "인천", "대구", "충남", "광주", "세종", "울산", "대전",
        "전남", "경남", "전북", "강원", "충북", "경북", "세종", "부산 사하구", "제주 제주시", "경기 성남시",
        "인천 남동구", "대전 유성구", "전남 여수시", "경남 창원시", "강원 강릉시"
    };

    /** 조회 구간은 모두 서로 다른 연도를 넘깁니다(예: 2025년 ○월~2026년 ○월). */
    private static final String[] PERIOD_CODES = {
            "2025-01~2026-06",
            "2024-09~2025-12",
            "2025-03~2026-02",
            "2025-06~2026-05",
            "2025-01~2026-12",
            "2024-11~2025-10",
            "2025-02~2026-08",
            "2025-04~2026-03",
            "2025-07~2026-06",
            "2024-12~2025-11",
    };

    private static final String[] METRICS = {
            "관광객 수",
            "관광 소비",
            "외국인 방문건수",
            "내국인 외지 방문건수",
            "숙박 방문건수",
            "검색건수",
    };

    public static List<DatalabTestCaseCatalog.Row> all() {
        List<PairDef> pairs = buildPairDefs();
        if (pairs.size() != PAIR_COUNT) {
            throw new IllegalStateException("Expected " + PAIR_COUNT + " pairs, got " + pairs.size());
        }
        List<DatalabTestCaseCatalog.Row> rows = new ArrayList<>(EXPECTED_CASE_COUNT);
        int globalIndex = 0;
        for (int i = 0; i < pairs.size(); i++) {
            PairDef pair = pairs.get(i);
            int pairNo = i + 1;
            String pairKey =
                    String.format("지역쌍검증 pair=%02d 기간=%s 지표=%s", pairNo, pair.period(), pair.metric());
            String questionA = composeQuestion(pair.regionA(), pair);
            String questionB = composeQuestion(pair.regionB(), pair);
            String[] normalized = normalizePair(questionA, questionB);
            validateQuestionLength(normalized[0], globalIndex);
            validateQuestionLength(normalized[1], globalIndex + 1);
            rows.add(
                    toRow(
                            pair.regionA(),
                            pair,
                            normalized[0],
                            pairKey + " 짝지역=" + pair.regionB() + " 동일조건·지역만 다른 데이터셋 기대"));
            rows.add(
                    toRow(
                            pair.regionB(),
                            pair,
                            normalized[1],
                            pairKey + " 짝지역=" + pair.regionA() + " 동일조건·지역만 다른 데이터셋 기대"));
            globalIndex += 2;
        }
        if (rows.size() != EXPECTED_CASE_COUNT) {
            throw new IllegalStateException(
                    "Expected " + EXPECTED_CASE_COUNT + " cases, got " + rows.size());
        }
        return rows.stream().map(DatalabTestCaseReferenceEnricher::enrich).toList();
    }

    static List<PairDef> buildPairDefs() {
        List<PairDef> list = new ArrayList<>(PAIR_COUNT);
        for (int i = 0; i < PAIR_COUNT; i++) {
            String regionA = REGION_POOL_A[i % REGION_POOL_A.length];
            String regionB = REGION_POOL_B[(i * 3 + 7) % REGION_POOL_B.length];
            if (regionA.equals(regionB)) {
                regionB = REGION_POOL_B[(i * 3 + 8) % REGION_POOL_B.length];
            }
            String period = PERIOD_CODES[i % PERIOD_CODES.length];
            String metric = METRICS[i % METRICS.length];
            list.add(new PairDef(regionA, regionB, period, toPeriodText(period), metric, i % 3));
        }
        return list;
    }

    static String composeQuestion(String region, PairDef pair) {
        String p = pair.periodText();
        String m = pair.metric();
        int v = pair.phrasing();
        return switch (m) {
            case "관광객 수" -> switch (v) {
                case 1 -> ""
                        + region
                        + " 쪽 "
                        + p
                        + " 이동통신 관광객 수 빅데이터 다운로드 해줘.";
                case 2 -> ""
                        + region
                        + "에서 "
                        + p
                        + " 이동통신 관광객 수 추이 데이터를 받고 싶어요.";
                default -> ""
                        + region
                        + " 지역 "
                        + p
                        + " 관광객 수 데이터 다운로드 해줘.";
            };
            case "관광 소비" -> switch (v) {
                case 1 -> ""
                        + region
                        + " "
                        + p
                        + " 신용카드 관광지출 통계 데이터 다운로드 해줘.";
                case 2 -> ""
                        + region
                        + "에서 "
                        + p
                        + " 신용카드 관광 소비액 데이터를 받고 싶어요.";
                default -> ""
                        + region
                        + " 기준 "
                        + p
                        + " 신용카드 관광소비 데이터 다운로드 해줘.";
            };
            case "외국인 방문건수" -> switch (v) {
                case 1 -> ""
                        + region
                        + " "
                        + p
                        + " 외국인 방문건수 데이터를 지역별 관광 현황에서 받아 주세요.";
                case 2 -> ""
                        + region
                        + " 지역 "
                        + p
                        + " 외국인 방문건수 데이터를 받고 싶어요.";
                default -> ""
                        + region
                        + "에서 "
                        + p
                        + " 외국인 방문건수 데이터 다운로드 해줘.";
            };
            case "내국인 외지 방문건수" -> switch (v) {
                case 1 -> ""
                        + region
                        + " "
                        + p
                        + " 내국인 외지 방문건수 데이터를 지역별 관광 현황에서 받아 주세요.";
                case 2 -> ""
                        + region
                        + " 쪽 "
                        + p
                        + " 내국인 외지 방문건수 데이터를 받고 싶습니다.";
                default -> ""
                        + region
                        + "에서 "
                        + p
                        + " 내국인 외지 방문 데이터 다운로드 해줘.";
            };
            case "숙박 방문건수" -> switch (v) {
                case 1 -> ""
                        + region
                        + " "
                        + p
                        + " 숙박여행객 방문건수 데이터를 지역별 관광 현황에서 받아 주세요.";
                case 2 -> ""
                        + region
                        + " 지역 "
                        + p
                        + " 숙박 방문건수 통계 데이터를 받고 싶습니다.";
                default -> ""
                        + region
                        + "에서 "
                        + p
                        + " 숙박 관광객 방문건수 데이터 다운로드 해줘.";
            };
            case "검색건수" -> switch (v) {
                case 1 -> ""
                        + region
                        + " "
                        + p
                        + " 내비게이션 관광지 검색건수 빅데이터를 받아 주세요.";
                case 2 -> ""
                        + region
                        + "에서 "
                        + p
                        + " 내비 관광지 검색건수 데이터를 받고 싶어요.";
                default -> ""
                        + region
                        + " 기준 "
                        + p
                        + " 내비 검색 데이터 다운로드 해줘.";
            };
            default -> ""
                    + region
                    + " "
                    + p
                    + " "
                    + m
                    + " 관련 데이터 다운로드 해줘.";
        };
    }

    /** 질문에서 지역명만 제거한 골격 — 쌍 내 동일 여부 검증용 */
    static String questionSkeleton(String question, String region) {
        return question.replace(region, "□");
    }

    private static DatalabTestCaseCatalog.Row toRow(
            String region, PairDef pair, String question, String judgeContext) {
        return new DatalabTestCaseCatalog.Row(
                TestCaseCategory.DATA_DOWNLOAD,
                question,
                region,
                pair.period(),
                pair.metric(),
                "지역별 관광 현황",
                judgeContext);
    }

    static String toPeriodText(String period) {
        if (period == null || !period.contains("~")) {
            return period != null ? period : "";
        }
        String[] parts = period.split("~", 2);
        return ymToKorean(parts[0].trim()) + "부터 " + ymToKorean(parts[1].trim()) + "까지";
    }

    private static String ymToKorean(String ym) {
        String[] p = ym.split("-", 2);
        if (p.length != 2) {
            return ym;
        }
        int month = Integer.parseInt(p[1]);
        return p[0] + "년 " + month + "월";
    }

    /** 쌍 내 두 질문 문장 골격을 맞추고, 데이터랩 채팅 입력 한도(100자)만 적용합니다. */
    private static String[] normalizePair(String rawA, String rawB) {
        String a = stripLegacyPadding(rawA.replaceAll("\\s+", " ").trim());
        String b = stripLegacyPadding(rawB.replaceAll("\\s+", " ").trim());
        int overflow = Math.max(0, Math.max(a.length(), b.length()) - MAX_QUESTION_CHARS);
        if (overflow > 0) {
            a = a.substring(0, a.length() - overflow).trim();
            b = b.substring(0, b.length() - overflow).trim();
        }
        a = capAtMax(a);
        b = capAtMax(b);
        return new String[] {a, b};
    }

    private static final int MAX_QUESTION_CHARS = 100;

    /** 예전 80자 패딩·시드에 남아 있을 수 있는 보조 문구 제거 */
    static String stripLegacyPadding(String question) {
        if (question == null || question.isBlank()) {
            return question;
        }
        String q = question;
        String[] legacy = {
            " 한국관광 데이터랩 빅데이터에서 통계를 받을게요. 업무 보고·분석에 활용할 예정입니다.",
            " 한국관광 데이터랩에서 받을게요.",
            " 관광 빅데이터 데이터 부탁드립니다.",
            " 데이터 제공 부탁드립니다.",
            " 조회기간 그대로 부탁합니다.",
            " 기간 유지 부탁드립니다.",
            " 지표·기간 조건 그대로요.",
        };
        for (String suffix : legacy) {
            q = q.replace(suffix, "");
        }
        q = q.replace("데이터를 데이터랩에서 받아 주세요.", "데이터 다운로드 해줘.");
        q = q.replace("데이터를 추천해주세요.", "데이터 다운로드 해줘.");
        q = q.replace("데이터랩에서 받아 주세요.", "다운로드 해줘.");
        q = q.replace("데이터랩에서 제공해 주세요.", "다운로드 해줘.");
        q = q.replace("를 추천해주세요.", " 다운로드 해줘.");
        return q.replaceAll("\\s+", " ").trim();
    }

    private static String capAtMax(String q) {
        if (q.length() <= MAX_QUESTION_CHARS) {
            return q;
        }
        q = q.substring(0, MAX_QUESTION_CHARS).trim();
        if (q.endsWith("·") || q.endsWith(",")) {
            q = q.substring(0, q.length() - 1).trim();
        }
        return q;
    }

    private static void validateQuestionLength(String question, int index) {
        int len = question.length();
        if (len > MAX_QUESTION_CHARS) {
            throw new IllegalStateException(
                    "Question #" + (index + 1) + " length " + len + " (max " + MAX_QUESTION_CHARS + "): " + question);
        }
        if (question.isBlank()) {
            throw new IllegalStateException("Question #" + (index + 1) + " is blank");
        }
    }
}