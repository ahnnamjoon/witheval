package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;

/**
 * 데이터랩 챗봇 메뉴 안내·다운로드 시 데이터원 접근 우선순위(운영 표준).
 * 동일 주제축에서 표의 숫자가 작을수록 우선 추천·정답에 가깝다. '메뉴안내' 셀은 경로 안내만.
 */
public final class DatalabMenuAccessPriorityRegistry {

    private DatalabMenuAccessPriorityRegistry() {}

    public enum TopicAxis {
        DOMESTIC("내국인"),
        FOREIGN("외국인"),
        SPENDING("소비"),
        MICE("MICE"),
        LODGING("숙박"),
        OTHER("기타");

        private final String label;

        TopicAxis(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private record RankedSource(String dataType, int priority, boolean menuGuidanceOnly) {}

    private static final List<DataSourceRow> TABLE = List.of(
            row(1, "MICE 산업통계 조사", cell(TopicAxis.MICE, 2)),
            row(2, "MICE 참가자 조사", cell(TopicAxis.MICE, 3)),
            row(3, "관광 VOC 데이터", menuGuidance(TopicAxis.OTHER)),
            row(4, "국민여행조사", cell(TopicAxis.DOMESTIC, 1)),
            row(5, "국제회의 현황조사", cell(TopicAxis.MICE, 1)),
            row(6, "내비게이션 데이터", cell(TopicAxis.DOMESTIC, 3), cell(TopicAxis.FOREIGN, 3)),
            row(7, "세계관광통계", menuGuidance(TopicAxis.OTHER)),
            row(8, "신용카드 데이터", cell(TopicAxis.SPENDING, 1)),
            row(9, "외래관광객조사", cell(TopicAxis.FOREIGN, 1)),
            row(10, "잠재 방한여행객 조사", cell(TopicAxis.FOREIGN, 5)),
            row(11, "지방행정인허가 관광사업체 데이터", menuGuidance(TopicAxis.OTHER)),
            row(12, "지방행정인허가 숙박업체 데이터", cell(TopicAxis.LODGING, 3)),
            row(13, "통신데이터(KT)", cell(TopicAxis.DOMESTIC, 2), cell(TopicAxis.LODGING, 2)),
            row(14, "통신데이터(SKT)", cell(TopicAxis.FOREIGN, 2), cell(TopicAxis.LODGING, 2)),
            row(15, "한국관광통계", cell(TopicAxis.FOREIGN, 4)),
            row(16, "해외한류실태조사", menuGuidance(TopicAxis.OTHER)),
            row(17, "숙박데이터(온다)", cell(TopicAxis.LODGING, 1)));

    public static boolean appliesTo(TestCaseCategory category) {
        return category == TestCaseCategory.MENU_GUIDANCE
                || category == TestCaseCategory.DATA_DOWNLOAD
                || category == TestCaseCategory.DATA_SOURCE_PRIORITY;
    }

    /** 참조 텍스트에 등장하는 데이터종류 중 해당 축 최소 순위(작을수록 우선). */
    public static int detectReferencedRank(TopicAxis axis, String blob) {
        if (blob == null || blob.isBlank()) {
            return -1;
        }
        int best = Integer.MAX_VALUE;
        for (RankedSource s : rankedForAxis(axis)) {
            if (s.menuGuidanceOnly()) {
                continue;
            }
            if (mentionsDataSource(blob, s.dataType())) {
                best = Math.min(best, s.priority());
            }
        }
        return best == Integer.MAX_VALUE ? -1 : best;
    }

    private static boolean mentionsDataSource(String blob, String dataType) {
        String h = blob.toLowerCase(Locale.ROOT);
        return switch (dataType) {
            case "MICE 산업통계 조사" -> h.contains("mice 산업통계") || h.contains("산업통계 조사");
            case "MICE 참가자 조사" -> h.contains("mice 참가자") || h.contains("참가자 조사");
            case "국민여행조사" -> h.contains("국민여행");
            case "국제회의 현황조사" -> h.contains("국제회의");
            case "내비게이션 데이터" -> h.contains("내비");
            case "신용카드 데이터" -> h.contains("신용카드");
            case "외래관광객조사" -> h.contains("외래관광객");
            case "잠재 방한여행객 조사" -> h.contains("잠재 방한") || h.contains("잠재수요");
            case "지방행정인허가 숙박업체 데이터" ->
                    h.contains("인허가 숙박") || h.contains("숙박업체") || h.contains("숙박업종별");
            case "통신데이터(KT)", "통신데이터(SKT)" -> h.contains("이동통신") || h.contains("통신데이터");
            case "한국관광통계" -> h.contains("한국관광통계");
            case "숙박데이터(온다)" ->
                    h.contains("온다")
                            || h.contains("숙박데이터")
                            || h.contains("숙박여행 현황")
                            || h.contains("ota");
            default -> h.contains(dataType.toLowerCase(Locale.ROOT));
        };
    }

    public static TopicAxis inferTopicAxis(TestCase testCase, String question) {
        String blob = concat(testCase != null ? testCase.getExpectedMetric() : null, question);
        if (blob == null || blob.isBlank()) {
            return TopicAxis.OTHER;
        }
        String t = blob.toLowerCase(Locale.ROOT);
        if (containsAny(t, "mice", "회의", "컨벤션")) {
            return TopicAxis.MICE;
        }
        if (containsAny(t, "숙박", "온다")) {
            return TopicAxis.LODGING;
        }
        if (containsAny(t, "소비", "지출", "총소비", "관광소비", "관광지출")) {
            return TopicAxis.SPENDING;
        }
        if (containsAny(t, "외국인", "외래", "방한", "입국", "잠재")) {
            return TopicAxis.FOREIGN;
        }
        if (containsAny(t, "내국인", "국민여행", "관광객 수", "방문건수", "이동통신", "내비", "검색건수")) {
            return TopicAxis.DOMESTIC;
        }
        return TopicAxis.OTHER;
    }

    /** Judge·의도 평가용 안내 문단 */
    public static String judgePromptBlock(TestCase testCase, String question) {
        if (testCase == null || !appliesTo(testCase.getCategory())) {
            return "";
        }
        if (testCase.getCategory() == TestCaseCategory.DATA_SOURCE_PRIORITY) {
            TopicAxis axis = axisFromMetricLabel(testCase.getExpectedMetric());
            return priorityPromptBlock(axis);
        }
        TopicAxis axis = inferTopicAxis(testCase, question);
        StringBuilder sb = new StringBuilder();
        sb.append("메뉴·다운로드 데이터원 우선순위(운영 표):\n");
        sb.append("- 동일 주제축에서 표 숫자가 ").append("작을수록 우선").append("(1>2>…>5).\n");
        sb.append("- 셀 값이 「메뉴안내」인 데이터종류는 다운로드가 아니라 화면·메뉴 경로 안내만 기대.\n");
        sb.append("* 기본원칙: 동일주제 통계(보고서)→빅데이터; 빅데이터는 통신데이터→내비게이션; ")
                .append("소비는 검색어 없으면 신한 신용카드만 노출.\n");
        sb.append("이 질문 추정 주제축: ").append(axis.label()).append("\n");
        sb.append("해당 축 우선순위(숫자 작은 순): ").append(formatRanked(axis)).append("\n");
        return sb.toString();
    }

    private static String priorityPromptBlock(TopicAxis axis) {
        StringBuilder sb = new StringBuilder();
        sb.append("데이터원 우선순위 평가 세트:\n");
        sb.append("- 질문은 메뉴·경로가 아닌 일반 데이터·통계 니즈이며, ").append(axis.label()).append(" 축에 맞는 답변이어야 합니다.\n");
        sb.append("- 답변은 운영 표에서 순위 숫자가 작은 데이터종류(또는 해당 출처)를 먼저 제시·근거로 삼아야 합니다.\n");
        sb.append("- 사용자가 경로를 묻지 않아도, 우선 데이터원 안내가 골든 답과 일치하는지 봅니다.\n");
        sb.append("- 셀 「메뉴안내」 데이터종류는 이 세트에 포함하지 않습니다.\n");
        sb.append("* 기본원칙: 동일주제 통계(보고서)→빅데이터; 빅데이터는 통신데이터→내비게이션; 소비는 신용카드 기본.\n");
        sb.append("해당 축 우선순위: ").append(formatRanked(axis)).append("\n");
        return sb.toString();
    }

    public static TopicAxis axisFromMetricLabel(String metric) {
        if (metric == null) {
            return TopicAxis.OTHER;
        }
        for (TopicAxis axis : TopicAxis.values()) {
            if (axis.label().equals(metric.trim())) {
                return axis;
            }
        }
        return TopicAxis.OTHER;
    }

    static List<RankedSource> rankedForAxis(TopicAxis axis) {
        List<RankedSource> list = new ArrayList<>();
        for (DataSourceRow r : TABLE) {
            for (AxisCell c : r.cells()) {
                if (c.axis() == axis) {
                    list.add(new RankedSource(r.name(), c.priority(), c.menuGuidanceOnly()));
                }
            }
        }
        list.sort(Comparator.comparingInt(RankedSource::priority));
        return list;
    }

    private static String formatRanked(TopicAxis axis) {
        List<RankedSource> ranked = rankedForAxis(axis);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ranked.size(); i++) {
            RankedSource s = ranked.get(i);
            if (i > 0) {
                sb.append(" > ");
            }
            sb.append(s.dataType());
            if (s.menuGuidanceOnly()) {
                sb.append("(메뉴안내)");
            } else {
                sb.append("(").append(s.priority()).append(")");
            }
        }
        return sb.toString();
    }

    private record AxisCell(TopicAxis axis, int priority, boolean menuGuidanceOnly) {}

    private record DataSourceRow(int no, String name, List<AxisCell> cells) {}

    private static DataSourceRow row(int no, String name, AxisCell... cells) {
        return new DataSourceRow(no, name, List.of(cells));
    }

    private static AxisCell cell(TopicAxis axis, int priority) {
        return new AxisCell(axis, priority, false);
    }

    private static AxisCell menuGuidance(TopicAxis axis) {
        return new AxisCell(axis, 0, true);
    }

    private static String concat(String metric, String question) {
        if (metric == null && question == null) {
            return null;
        }
        return (metric == null ? "" : metric) + " " + (question == null ? "" : question);
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) {
                return true;
            }
        }
        return false;
    }
}