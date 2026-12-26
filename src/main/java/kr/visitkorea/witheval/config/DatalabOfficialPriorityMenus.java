package kr.visitkorea.witheval.config;

import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;

/**
 * 운영 데이터원 우선순위 평가용 GNB 메뉴·탭·카드 — 데이터랩 공식 경로(고객문의·포털 화면)와 정렬.
 *
 * @see DatalabTestCaseReferenceEnricher 빅데이터·지역별 분석 경로
 * @see CustomerInquiryTestCaseCatalog 공식 안내 문구
 */
final class DatalabOfficialPriorityMenus {

    private DatalabOfficialPriorityMenus() {}

    record Binding(String menu, String tab, String card, String menuHint, String dataLabel) {}

    static Binding forAxisRank(TopicAxis axis, int rank) {
        return switch (axis) {
            case DOMESTIC ->
                    switch (rank) {
                        case 1 -> surveyTravel("국민여행조사", "국민여행조사");
                        case 2 -> bigDataTelecomVisitors("통신데이터(KT)");
                        case 3 -> bigDataNavigation("내비게이션 데이터");
                        default -> throw illegalRank(axis, rank);
                    };
            case FOREIGN ->
                    switch (rank) {
                        case 1 -> surveyTravel("외래관광객조사", "외래관광객조사");
                        case 2 -> bigDataTelecomVisitors("통신데이터(SKT)");
                        case 3 -> bigDataNavigation("내비게이션 데이터");
                        case 4 -> publishedStats("한국관광통계", "한국관광통계");
                        case 5 -> surveyUnderStats("잠재 방한여행객 조사", "잠재 방한여행객 조사");
                        default -> throw illegalRank(axis, rank);
                    };
            case SPENDING -> bigDataCardSpending();
            case MICE ->
                    switch (rank) {
                        case 1 -> publishedStats("국제회의 현황조사", "국제회의 현황조사");
                        case 2 -> publishedStats("MICE 산업통계 조사연구", "MICE 산업통계 조사연구");
                        case 3 -> publishedStats("MICE 참가자 조사", "MICE 참가자 조사");
                        default -> throw illegalRank(axis, rank);
                    };
            case LODGING ->
                    switch (rank) {
                        case 1 -> themeLodgeOnda();
                        case 2 -> regionalStayTelecom();
                        case 3 -> licensedLodgingBusiness();
                        default -> throw illegalRank(axis, rank);
                    };
            case OTHER -> throw illegalRank(axis, rank);
        };
    }

    /** 관광통계/실태조사 > (잠재 방한 등 여행실태조사와 동급 GNB) */
    private static Binding surveyUnderStats(String tabAndCard, String dataLabel) {
        return new Binding(
                "관광통계/실태조사",
                tabAndCard,
                tabAndCard,
                tabAndCard,
                dataLabel);
    }

    /** 관광통계/실태조사 > 여행실태조사 > (국민|외래)여행조사 */
    private static Binding surveyTravel(String tabAndCard, String dataLabel) {
        return new Binding(
                "관광통계/실태조사 > 여행실태조사",
                tabAndCard,
                tabAndCard,
                "여행실태조사",
                dataLabel);
    }

    /** 관광통계/실태조사 > 관광통계/발간보고서 */
    private static Binding publishedStats(String reportTitle, String dataLabel) {
        return new Binding(
                "관광통계/실태조사 > 관광통계/발간보고서",
                "발간보고서",
                reportTitle,
                "관광통계/발간보고서",
                dataLabel);
    }

    private static Binding bigDataTelecomVisitors(String dataLabel) {
        return new Binding("빅데이터", "이동통신", "지역별 방문자수", "이동통신", dataLabel);
    }

    private static Binding bigDataNavigation(String dataLabel) {
        return new Binding(
                "빅데이터",
                "내비게이션",
                "지역별 관광지 검색순위",
                "내비게이션",
                dataLabel);
    }

    private static Binding bigDataCardSpending() {
        return new Binding(
                "빅데이터",
                "신용카드",
                "지역별 관광지출액",
                "신용카드",
                "신용카드 데이터");
    }

    /** 숙박데이터(온다) — GNB 테마별 분석 > 숙박여행 현황 (화면 내 예약추이·OTA) */
    private static Binding themeLodgeOnda() {
        return new Binding(
                "테마별 분석",
                "숙박여행 현황",
                "예약추이",
                "숙박여행 현황(온다·OTA)",
                "숙박데이터(온다)");
    }

    /** 숙박 축 통신데이터 — 지역별 현황 > 숙박/체류시간 (이동통신 기반, 고객문의 공식 경로) */
    private static Binding regionalStayTelecom() {
        return new Binding(
                "지역별 분석 > 지역별 현황",
                "숙박/체류시간",
                "숙박방문자 비율 추이",
                "이동통신",
                "통신데이터(KT)");
    }

    private static Binding licensedLodgingBusiness() {
        return new Binding(
                "관광산업 분석",
                "숙박업종별 세부현황",
                "업종별 숙박시설 수",
                "숙박업종별 세부현황",
                "지방행정인허가 숙박업체 데이터");
    }

    private static IllegalArgumentException illegalRank(TopicAxis axis, int rank) {
        return new IllegalArgumentException("rank " + rank + " for " + axis);
    }
}