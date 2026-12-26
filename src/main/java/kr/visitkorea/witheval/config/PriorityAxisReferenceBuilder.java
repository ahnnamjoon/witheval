package kr.visitkorea.witheval.config;

import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;
import kr.visitkorea.witheval.config.DatalabOfficialPriorityMenus.Binding;

/** 운영 우선순위 표에 맞는 참조 답변·메뉴 메타 생성. */
final class PriorityAxisReferenceBuilder {

    private PriorityAxisReferenceBuilder() {}

    static DatalabTestCaseCatalog.Row build(
            TopicAxis axis,
            int expectedRank,
            String question,
            String region,
            String period,
            String menuHint) {
        Binding primary = DatalabOfficialPriorityMenus.forAxisRank(axis, expectedRank);
        String judge =
                "axis="
                        + axis.name()
                        + ";expectedRank="
                        + expectedRank
                        + ";일반 질문·답변에서 표 순위(작을수록 우선) 데이터종류를 먼저 안내";
        String ref = composeReference(axis, expectedRank, primary, region, period);
        return new DatalabTestCaseCatalog.Row(
                kr.visitkorea.witheval.domain.TestCaseCategory.DATA_SOURCE_PRIORITY,
                question,
                region,
                period,
                axis.label(),
                menuHint != null ? menuHint : primary.menuHint(),
                judge,
                primary.menu(),
                primary.tab(),
                primary.card(),
                ref);
    }

    private static String composeReference(
            TopicAxis axis, int expectedRank, Binding primary, String region, String period) {
        boolean hasRegion = region != null && !region.isBlank();
        boolean hasPeriod = period != null && !period.isBlank();
        String lead =
                "주제축 "
                        + axis.label()
                        + " 기준 우선 데이터원은 "
                        + primary.dataLabel()
                        + "(순위 "
                        + expectedRank
                        + ")입니다. ";
        String path = navigationPhrase(primary) + ". ";
        String access = accessPhrase(hasRegion, region, hasPeriod, period);
        String principles =
                "동일 주제는 통계(보고서)를 빅데이터보다 먼저 안내하고, 빅데이터는 통신데이터→내비게이션 순입니다. "
                        + "관광 소비·지출 질의는 신용카드(신한) 데이터를 기본으로 안내합니다.";
        return (lead + path + access + principles).trim();
    }

    private static String accessPhrase(
            boolean hasRegion, String region, boolean hasPeriod, String period) {
        if (!hasRegion && !hasPeriod) {
            return "조건에 맞게 지역·기간을 설정해 조회합니다. ";
        }
        if (hasRegion && !hasPeriod) {
            return "지역 「" + region.trim() + "」를 선택하고 필요한 기간 등 조건을 설정해 조회합니다. ";
        }
        if (!hasRegion && hasPeriod) {
            return "기간 「" + period.trim() + "」 등 조건을 설정해 조회합니다. ";
        }
        return "지역 「"
                + region.trim()
                + "」·기간 「"
                + period.trim()
                + "」 조건을 설정해 조회합니다. ";
    }

    private static String navigationPhrase(Binding b) {
        if (b.menu().contains("발간보고서")) {
            return "GNB 「"
                    + b.menu()
                    + "」에서 「"
                    + b.tab()
                    + "」 보고서(「"
                    + b.card()
                    + "」)를 확인합니다";
        }
        if (b.menu().contains("여행실태조사")) {
            return "GNB 「" + b.menu() + "」에서 「" + b.tab() + "」 조사 화면을 확인합니다";
        }
        if ("관광통계/실태조사".equals(b.menu())) {
            return "GNB 「관광통계/실태조사」> 「" + b.tab() + "」 화면";
        }
        if ("관광산업 분석".equals(b.menu())) {
            return "GNB 「관광산업 분석」> 「" + b.tab() + "」> 「" + b.card() + "」";
        }
        if (b.menu().startsWith("지역별 분석")) {
            return "GNB 「지역별 분석」> 「지역별 현황」> 「" + b.tab() + "」 탭의 「" + b.card() + "」";
        }
        if ("테마별 분석".equals(b.menu())) {
            return "GNB 「테마별 분석」> 「"
                    + b.tab()
                    + "」 화면의 「"
                    + b.card()
                    + "」 영역(「숙박 예약추이」 등 OTA·온다 예약 지표)";
        }
        return "GNB 「" + b.menu() + "」> 「" + b.tab() + "」> 「" + b.card() + "」 화면";
    }
}