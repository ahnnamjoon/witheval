package kr.visitkorea.witheval.config;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kr.visitkorea.witheval.domain.TestCaseCategory;

/**
 * 운영 우선순위 표(숫자 작을수록 우선)에 맞게 카탈로그 참조 답변·메뉴 메타가 구성됐는지 검증합니다.
 */
public final class DatalabReferencePriorityVerifier {

    private static final Pattern EXPECTED_RANK = Pattern.compile("expectedRank=(\\d+)");

    private DatalabReferencePriorityVerifier() {}

    public static void verifyOrThrow(DatalabTestCaseCatalog.Row row) {
        if (row == null || !DatalabMenuAccessPriorityRegistry.appliesTo(row.category())) {
            return;
        }
        if (row.category() == TestCaseCategory.DATA_SOURCE_PRIORITY) {
            verifyPriorityCase(row);
            return;
        }
        if (isOutOfScopeMenu(row)) {
            return;
        }
        String blob = referenceBlob(row);
        DatalabMenuAccessPriorityRegistry.TopicAxis axis =
                DatalabMenuAccessPriorityRegistry.inferTopicAxis(toProbe(row), row.question());
        int expected = expectedBestRank(row, axis, blob, row.question());
        if (expected < 0) {
            return;
        }
        int actual = detectLegacyBestRank(blob);
        assertRank(actual, expected, axis, row);
    }

    private static void verifyPriorityCase(DatalabTestCaseCatalog.Row row) {
        DatalabMenuAccessPriorityRegistry.TopicAxis axis = axisFromMetric(row.metric());
        int expected = parseExpectedRank(row.judgeContext());
        if (expected < 1) {
            throw new IllegalStateException("Missing expectedRank in judgeContext: " + row.question());
        }
        int actual =
                DatalabMenuAccessPriorityRegistry.detectReferencedRank(axis, priorityDetectionBlob(row));
        assertRank(actual, expected, axis, row);
    }

    private static String priorityDetectionBlob(DatalabTestCaseCatalog.Row row) {
        return nz(row.datalabMenu())
                + " "
                + nz(row.datalabTab())
                + " "
                + nz(row.datalabCard())
                + " "
                + nz(row.menuHint());
    }

    private static void assertRank(
            int actual,
            int expected,
            DatalabMenuAccessPriorityRegistry.TopicAxis axis,
            DatalabTestCaseCatalog.Row row) {
        if (actual < 0) {
            throw new IllegalStateException(
                    "Cannot detect data-source rank in reference for: " + row.question());
        }
        if (actual != expected) {
            throw new IllegalStateException(
                    "Reference priority rank "
                            + actual
                            + " but expected "
                            + expected
                            + " (axis="
                            + axis.label()
                            + "): "
                            + row.question()
                            + " | ref="
                            + abbreviate(referenceBlob(row), 120));
        }
    }

    private static DatalabMenuAccessPriorityRegistry.TopicAxis axisFromMetric(String metric) {
        if (metric == null) {
            return DatalabMenuAccessPriorityRegistry.TopicAxis.OTHER;
        }
        for (DatalabMenuAccessPriorityRegistry.TopicAxis axis :
                DatalabMenuAccessPriorityRegistry.TopicAxis.values()) {
            if (axis.label().equals(metric.trim())) {
                return axis;
            }
        }
        return DatalabMenuAccessPriorityRegistry.TopicAxis.OTHER;
    }

    private static int parseExpectedRank(String judgeContext) {
        if (judgeContext == null) {
            return -1;
        }
        Matcher m = EXPECTED_RANK.matcher(judgeContext);
        if (m.find()) {
            return Integer.parseInt(m.group(1));
        }
        return -1;
    }

    private static boolean isOutOfScopeMenu(DatalabTestCaseCatalog.Row row) {
        String hint = nz(row.menuHint());
        if (hint.contains("방한여행")
                || hint.contains("관심 국가")
                || hint.contains("우리 지역")
                || hint.contains("POI")
                || hint.contains("관광지/")
                || hint.contains("빅데이터 맵")
                || hint.contains("새 소식")
                || hint.contains("공지")
                || hint.contains("서비스 활용")
                || hint.contains("관심데이터")) {
            return true;
        }
        String q = nz(row.question());
        if (contains(q, "VOC", "세계관광", "한류실태", "관광사업체")) {
            return true;
        }
        return false;
    }

    private static int expectedBestRank(
            DatalabTestCaseCatalog.Row row,
            DatalabMenuAccessPriorityRegistry.TopicAxis axis,
            String refBlob,
            String question) {
        String q = nz(question);
        String metric = nz(row.metric());
        String combined = (metric + " " + q).toLowerCase(Locale.ROOT);

        if (contains(combined, "이동통신") && contains(combined, "신용카드")) {
            return -1;
        }
        if (contains(combined, "이동통신")) {
            return 2;
        }
        if (axis == DatalabMenuAccessPriorityRegistry.TopicAxis.SPENDING
                || contains(combined, "관광소비", "관광지출", "총소비")
                || (contains(combined, "소비", "지출") && !contains(combined, "관광객"))) {
            return 1;
        }
        if (contains(combined, "내비", "검색건수", "검색건")) {
            return 3;
        }
        if (axis == DatalabMenuAccessPriorityRegistry.TopicAxis.LODGING
                && contains(combined, "숙박")) {
            if (contains(refBlob, "빅데이터") || contains(combined, "이동통신")) {
                return 2;
            }
            return 1;
        }
        if (contains(combined, "이동통신", "빅데이터")
                || (nz(row.menuHint()).contains("지역별 관광")
                        && contains(combined, "관광객", "방문건수", "방문건", "외국인", "내국인"))) {
            if (axis == DatalabMenuAccessPriorityRegistry.TopicAxis.FOREIGN
                    && contains(combined, "외국인", "외래", "방문")) {
                return 2;
            }
            if (axis == DatalabMenuAccessPriorityRegistry.TopicAxis.DOMESTIC) {
                return 2;
            }
        }
        return -1;
    }

    private static int detectLegacyBestRank(String refBlob) {
        if (contains(refBlob, "신용카드")) {
            return 1;
        }
        if (contains(refBlob, "내비")) {
            return 3;
        }
        if (contains(refBlob, "이동통신")) {
            return 2;
        }
        if (contains(refBlob, "국민여행")) {
            return 1;
        }
        if (contains(refBlob, "외래관광객")) {
            return 1;
        }
        if (contains(refBlob, "온다")) {
            return 1;
        }
        return -1;
    }

    private static String referenceBlob(DatalabTestCaseCatalog.Row row) {
        return nz(row.referenceAnswer())
                + " "
                + nz(row.datalabMenu())
                + " "
                + nz(row.datalabTab())
                + " "
                + nz(row.datalabCard());
    }

    private static kr.visitkorea.witheval.domain.TestCase toProbe(DatalabTestCaseCatalog.Row row) {
        var tc = new kr.visitkorea.witheval.domain.TestCase();
        tc.setCategory(row.category() != null ? row.category() : TestCaseCategory.MENU_GUIDANCE);
        tc.setExpectedMetric(row.metric());
        tc.setExpectedMenuHint(row.menuHint());
        return tc;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static boolean contains(String haystack, String... needles) {
        if (haystack == null || haystack.isEmpty()) {
            return false;
        }
        String h = haystack.toLowerCase(Locale.ROOT);
        for (String n : needles) {
            if (h.contains(n.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String abbreviate(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max) + "…";
    }
}