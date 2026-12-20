package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.domain.TestCaseCategory;

/**
 * GNB 전체 메뉴를 대상으로 한 메뉴 안내 평가 세트 (100건, 질문 80~100자).
 */
public final class MenuGuidanceFullMenuTestCaseCatalog {

    private MenuGuidanceFullMenuTestCaseCatalog() {}

    public static final int EXPECTED_CASE_COUNT = 100;

    public static final String SET_NAME = "메뉴 안내 전체메뉴 평가 100건";

    public static final String SET_DESCRIPTION =
            "v1.0 — GNB 전 메뉴·대시보드 대상 메뉴 안내 100건 (질문 80~100자, 관광 업무·복합 질의, 다운로드 의도 제외)";

    /** region, metric, menuHint, persona/goal 키 */
    private static final String[][] SPECS = {
            {"서울", "관광객 수", "지역별 관광 현황", "B"},
            {"부산", "관광 소비", "지역별 관광 현황", "B"},
            {"제주", "외국인 방문건수", "지역별 관광 현황", "A"},
            {"경기", "내국인 외지 방문건수", "지역별 관광 현황", "A"},
            {"인천", "숙박 방문건수", "지역별 관광 현황", "A"},
            {"강원", "관광객 수", "지역별 관광 현황", "B"},
            {"전북", "관광소비", "지역별 관광 현황", "A"},
            {"경북", "관광총소비", "지역별 관광 현황", "A"},
            {"충남", "관광객 수", "지역별 관광 현황", "B"},
            {"전남", "관광 소비", "지역별 관광 현황", "B"},
            {"세종", "내국인 외지 방문건수", "지역별 관광 현황", "A"},
            {"울산", "외국인 방문건수", "지역별 관광 현황", "A"},
            {"대구", "관광소비", "지역별 관광 현황", "B"},
            {"광주", "관광객 수", "지역별 관광 현황", "A"},
            {"대전", "숙박 방문건수", "지역별 관광 현황", "B"},
            {"서울 종로구", "관광소비", "지역별 관광 현황", "A"},
            {"부산 해운대", "관광객 수", "지역별 관광 현황", "B"},
            {"경남 통영", "관광 소비", "지역별 관광 현황", "A"},
            {"강원 속초", "외국인 방문건수", "지역별 관광 현황", "B"},
            {"전북 전주", "내국인 외지 방문건수", "지역별 관광 현황", "A"},
            {null, "관광객 수", "지역별 관광 현황", "C"},
            {null, "관광 소비", "지역별 관광 현황", "C"},
            {null, "방문건수", "지역별 관광 현황", "D"},
            {null, "관광 현황", "지역별 관광 현황", "E"},
            {null, null, "지역별 관광 현황", "F"},
            {"전국", "관광총소비", "지역별 관광 현황", "A"},
            {"서울", "관광객 수", "지역별 관광 현황", "G"},
            {"부산", "관광지 검색", "지역별 관광 현황", "H"},
            {"제주", "검색건수", "지역별 관광 현황", "H"},
            {"경기", "관광객 수", "지역별 관광 현황", "I"},
            {"서울", "관광객 수", "지역별 관광 현황", "J"},
            {"인천", "관광 소비", "지역별 관광 현황", "J"},
            {"강원", "관광지출", "지역별 관광 현황", "J"},
            {"충북", "내비 검색건수", "지역별 관광 현황", "H"},
            {"경남", "이동통신 방문자", "지역별 관광 현황", "I"},
            {null, "방한 외래객수 추이", "방한여행", "K"},
            {null, "외국인 관광소비", "방한여행", "K"},
            {null, "한류관광 소비추이", "방한여행", "L"},
            {null, "K공연 소비", "방한여행", "L"},
            {null, "크루즈", "방한여행", "M"},
            {null, "의료관광", "방한여행", "M"},
            {"일본", "방한시장", "관심 국가 방한시장 리포트", "N"},
            {"중국", "방한시장", "관심 국가 방한시장 리포트", "N"},
            {"미국", "방한시장", "관심 국가 방한시장 리포트", "N"},
            {"대만", "방한 입국", "관심 국가 방한시장 리포트", "N"},
            {"베트남", "방한시장", "관심 국가 방한시장 리포트", "O"},
            {"태국", "방한시장", "관심 국가 방한시장 리포트", "O"},
            {"서울", "관광시장 리포트", "우리 지역 관광시장 리포트", "P"},
            {"부산", "리포트", "우리 지역 관광시장 리포트", "P"},
            {"제주", "AI 보고서", "우리 지역 관광시장 리포트", "P"},
            {"경주", "관광시장", "우리 지역 관광시장 리포트", "Q"},
            {"여수", "관광시장 리포트", "우리 지역 관광시장 리포트", "Q"},
            {null, "POI", "관광지/POI", "R"},
            {null, "인기관광지", "관광지/POI", "R"},
            {null, "빅데이터 맵", "빅데이터 맵", "S"},
            {null, "공지", "공지사항", "T"},
            {null, "해외시장동향", "새 소식", "T"},
            {null, "가이드", "서비스 활용 가이드", "U"},
            {null, null, "서비스 활용 가이드", "V"},
            {null, "관심데이터", "관심데이터", "W"},
            {null, null, "AI 검색", "X"},
            {null, null, "AI 검색", "Y"},
            {"강릉", "관광객 수", "지역별 관광 현황", "B"},
            {"안동", "관광 소비", "지역별 관광 현황", "A"},
            {"포항", "외국인 방문건수", "지역별 관광 현황", "B"},
            {"목포", "관광객 수", "지역별 관광 현황", "A"},
            {"춘천", "내국인 외지 방문건수", "지역별 관광 현황", "B"},
            {"원주", "숙박 방문건수", "지역별 관광 현황", "A"},
            {"수원", "관광소비", "지역별 관광 현황", "B"},
            {"성남", "관광객 수", "지역별 관광 현황", "A"},
            {"용인", "관광 소비", "지역별 관광 현황", "B"},
            {"김해", "관광객 수", "지역별 관광 현황", "A"},
            {"창원", "관광소비", "지역별 관광 현황", "B"},
            {"속초", "관광객 수", "지역별 관광 현황", "G"},
            {"남해", "관광 소비", "지역별 관광 현황", "G"},
            {"거제", "외국인 방문건수", "지역별 관광 현황", "G"},
            {"익산", "내국인 외지 방문건수", "지역별 관광 현황", "G"},
            {"군산", "관광소비", "지역별 관광 현황", "G"},
            {"당진", "관광객 수", "지역별 관광 현황", "I"},
            {"보령", "관광 소비", "지역별 관광 현황", "I"},
            {"태백", "관광객 수", "지역별 관광 현황", "I"},
            {"평창", "외국인 방문건수", "지역별 관광 현황", "I"},
            {null, "방한여행·국가별 분석", "방한여행", "Z"},
            {"싱가포르", "방한시장", "관심 국가 방한시장 리포트", "O"},
            {"홍콩", "방한시장", "관심 국가 방한시장 리포트", "O"},
            {"호주", "방한 입국", "관심 국가 방한시장 리포트", "O"},
            {"서울 강남", "관광시장 리포트", "우리 지역 관광시장 리포트", "Q"},
            {"부산 기장", "리포트", "우리 지역 관광시장 리포트", "Q"},
            {null, "한류관광 소비", "방한여행", "L"},
            {null, "외국인 관광", "방한여행", "K"},
            {"서울", "관광객 수", "지역별 관광 현황", "3종 빅데이터 탭"},
            {null, null, "지역별 관광 현황", "UI"},
            {null, "국내여행", "지역별 관광 현황", "메인 비주얼 탭"},
            {null, null, "로그인 필요", "관심데이터"},
            {null, null, "공지사항", "공지"},
            {"제주 서귀포", "관광 소비", "지역별 관광 현황", "B"},
            {"남양주", "관광객 수", "지역별 관광 현황", "A"},
            {"파주", "외국인 방문건수", "지역별 관광 현황", "B"},
            {"가평", "내국인 외지 방문건수", "지역별 관광 현황", "A"},
            {"양평", "숙박 방문건수", "지역별 관광 현황", "B"},
    };

    public static List<DatalabTestCaseCatalog.Row> all() {
        if (SPECS.length != EXPECTED_CASE_COUNT) {
            throw new IllegalStateException("Expected " + EXPECTED_CASE_COUNT + " specs, got " + SPECS.length);
        }
        List<DatalabTestCaseCatalog.Row> rows = new ArrayList<>(EXPECTED_CASE_COUNT);
        int index = 0;
        for (String[] spec : SPECS) {
            String region = empty(spec[0]);
            String metric = empty(spec[1]);
            String menuHint = empty(spec[2]);
            String variant = spec[3];
            String question = normalizeLength(composeQuestion(region, metric, menuHint, variant, index), index);
            validateQuestionLength(question, index);
            String judgeContext = judgeContextFor(variant, menuHint);
            rows.add(
                    new DatalabTestCaseCatalog.Row(
                            TestCaseCategory.MENU_GUIDANCE,
                            question,
                            region,
                            null,
                            metric,
                            menuHint,
                            judgeContext));
            index++;
        }
        return rows.stream().map(DatalabTestCaseReferenceEnricher::enrich).toList();
    }

    private static String composeQuestion(
            String region, String metric, String menuHint, String variant, int index) {
        String area = region != null ? region : "전국·시도";
        String indicator = metric != null ? metric : "관광·방문 지표";
        return switch (variant) {
            case "A" -> ""
                    + "지자체 "
                    + area
                    + " 관광정책 담당입니다. "
                    + indicator
                    + " 추이를 주민 설명 자료로 쓰려는데 GNB 지역별 관광 현황 쪽 화면 경로를 알려주세요.";
            case "B" -> ""
                    + "DMO에서 "
                    + area
                    + " 방문·소비를 비교하려 합니다. 빅데이터 이동통신·신용카드 중 "
                    + indicator
                    + " 볼 메뉴·탭·카드 위치를 단계별로 안내해 주세요.";
            case "C" -> ""
                    + "호텔·숙박 업계인데 시도별 "
                    + indicator
                    + " 를 벤치마킹하려 합니다. 데이터랩 GNB에서 지역별 관광 현황 대시보드에 들어가는 방법을 알려주세요.";
            case "D" -> ""
                    + "대학 연구실에서 내·외국인 "
                    + indicator
                    + " 차이를 설명해야 합니다. 공식 통계가 있는 지역별 분석 메뉴와 해당 카드 화면을 찾는 법을 알려주세요.";
            case "E" -> ""
                    + "관광 박람회 부스에서 데이터랩을 소개할 건데, "
                    + area
                    + " "
                    + indicator
                    + " 한눈에 보는 공식 화면이 어느 메뉴·탭인지 초보자도 이해되게 설명해 주세요.";
            case "F" -> ""
                    + "처음 데이터랩에 로그인했습니다. 시·군·구 단위로 관광 현황을 보려면 GNB 어디서 지역별 관광 현황으로 이동하면 되나요? ("
                    + (index + 1)
                    + "번)";
            case "G" -> ""
                    + "축제·이벤트 효과를 "
                    + area
                    + " "
                    + indicator
                    + " 로 검증하려 합니다. 빅데이터 또는 지역별 분석 중 어떤 경로가 맞는지 메뉴명 기준으로 안내해 주세요.";
            case "H" -> ""
                    + "여행사 기획자입니다. "
                    + area
                    + " "
                    + indicator
                    + " 로 수요를 보려면 내비게이션·검색 관련 빅데이터 화면은 GNB에서 어떻게 찾나요?";
            case "I" -> ""
                    + "광역 관광협의회에서 "
                    + area
                    + " "
                    + indicator
                    + " 를 월별로 공유하려 합니다. 이동통신 기반 방문자수 메뉴 경로를 알려주세요.";
            case "J" -> ""
                    + "신용카드 기반 "
                    + indicator
                    + " 를 "
                    + area
                    + " 관광소비 지표로 쓰고 싶습니다. 빅데이터 신용카드 탭 아래 어떤 카드 화면인지 안내 바랍니다.";
            case "K" -> ""
                    + "해외 마케팅팀입니다. "
                    + indicator
                    + " 를 보고 국가별 캠페인을 짤 건데 GNB 방한여행·국가별 분석 중 어디서 해당 카드를 여나요?";
            case "L" -> ""
                    + "한류 콘텐츠·K공연과 연계한 "
                    + indicator
                    + " 분석이 필요합니다. 방한여행 대시보드에서 해당 주제 카드 화면 위치를 알려주세요.";
            case "M" -> ""
                    + "테마관광 기획자입니다. "
                    + indicator
                    + " 통계를 정책 제안서에 넣으려 합니다. 방한여행 메뉴 구조와 관련 카드 이름을 안내해 주세요.";
            case "N" -> ""
                    + "KOTRA 해외지사에서 "
                    + area
                    + " 시장을 봅니다. 관심국가 방한시장 리포트 메뉴 경로와 국가 선택 화면까지 어떻게 가는지 알려주세요.";
            case "O" -> ""
                    + "항공·크루즈 업계인데 "
                    + area
                    + " "
                    + indicator
                    + " 를 파악하려 합니다. 국가별 AI 보고서·방한여행 중 공식 조회 화면을 찾는 방법을 알려주세요.";
            case "P" -> ""
                    + area
                    + " 관광산업 종사자입니다. 우리 지역 관광시장 리포트로 내·외국인 요약을 보고 싶은데 GNB AI 보고서 메뉴 경로를 알려주세요.";
            case "Q" -> ""
                    + "시·군·구 "
                    + area
                    + " 에서 "
                    + indicator
                    + " 를 주민 보고에 쓰려 합니다. 지역별 분석 > AI 보고서의 우리지역 리포트 화면 찾는 법을 안내해 주세요.";
            case "R" -> ""
                    + "관광지 운영사입니다. "
                    + area
                    + " "
                    + indicator
                    + " 순위를 확인하려 합니다. 인기관광지·POI 현황 메뉴가 GNB 지역별 분석 어디에 있는지 알려주세요.";
            case "S" -> ""
                    + "지도 기반으로 관광 지표를 보여주고 싶습니다. 테마별 분석의 관광 빅데이터 맵 서비스로 들어가는 메뉴·화면명을 안내해 주세요.";
            case "T" -> ""
                    + "데이터 정의 변경·보도자료를 확인하려 합니다. 새 소식·"
                    + indicator
                    + " 메뉴가 GNB 어디에 있고 어떤 화면에서 목록을 보나요?";
            case "U" -> ""
                    + "신규 직원 교육용으로 이용 가이드가 필요합니다. 서비스 활용 가이드·FAQ 화면은 데이터랩 메인 어디에서 들어갈 수 있나요?";
            case "V" -> ""
                    + "지표 용어·조회기간 규칙이 헷갈립니다. 용어 설명과 FAQ를 볼 수 있는 서비스 활용 가이드 메뉴 위치를 단계별로 알려주세요.";
            case "W" -> ""
                    + "자주 보는 대시보드를 모아두고 싶습니다. 로그인 후 마이페이지 관심데이터 기능은 어느 메뉴에서 설정·조회할 수 있는지 알려주세요.";
            case "X" -> ""
                    + "업무 중 메뉴 경로를 빠르게 묻고 싶습니다. 로그인 후 뜨는 AI 검색 플로팅 버튼은 어디서 열리고 어떤 질문에 답하나요?";
            case "Y" -> ""
                    + "모바일로도 메뉴를 찾아야 합니다. PC에서 AI 검색·지역별 관광 현황으로 가는 대표 경로를 비교해서 안내해 주세요.";
            case "Z" -> ""
                    + "국가별 분석과 방한여행 메뉴 차이가 헷갈립니다. "
                    + indicator
                    + " 볼 때 공식으로 먼저 들어가야 할 GNB 메뉴·카드 구조를 알려주세요.";
            case "3종 빅데이터 탭" -> ""
                    + "이동통신·신용카드·내비 세 가지 빅데이터 탭이 각각 어떤 지역 지표인지요? "
                    + area
                    + " "
                    + indicator
                    + " 볼 때 GNB 빅데이터에서 어느 탭·카드를 선택해야 하나요?";
            case "UI" -> ""
                    + "지역별 관광 현황에서 시·도·시군구를 바꾸는 선택 UI가 안 보입니다. 해당 화면 상단 지역 선택 위치와 메뉴 진입 경로를 알려주세요.";
            case "메인 비주얼 탭" -> ""
                    + "국내·지역여행 메인 대시보드와 지역별 분석 메뉴 관계가 궁금합니다. 국내여행 탭·카드에서 지역 현황으로 이어지는 경로를 알려주세요.";
            case "로그인 필요" -> ""
                    + "비로그인으로 볼 수 있는 메뉴와 회원 전용 기능이 궁금합니다. 관심데이터·리포트 저장은 어느 메뉴에서 이용 가능한지 안내해 주세요.";
            case "공지" -> ""
                    + "SKT 외국인 방문자 정의 변경 같은 공지를 찾으려 합니다. 공지사항 메뉴는 GNB 새 소식 아래 어떤 화면인지 경로를 알려주세요.";
            default -> ""
                    + area
                    + " "
                    + indicator
                    + " 관련 공식 화면을 찾으려 합니다. 데이터랩 GNB에서 "
                    + menuHint
                    + " 으로 가는 메뉴·탭·카드 경로를 알려주세요.";
        };
    }

    private static String judgeContextFor(String variant, String menuHint) {
        if ("3종 빅데이터 탭".equals(variant)) {
            return "3종 빅데이터";
        }
        if ("UI".equals(variant)) {
            return "지역 선택 UI 안내";
        }
        if ("메인 비주얼 탭".equals(variant)) {
            return "메인 비주얼 탭";
        }
        if ("로그인 필요".equals(variant)) {
            return "로그인 필요";
        }
        return "메뉴·화면 경로 안내";
    }

    private static String normalizeLength(String question, int index) {
        String q = question.replaceAll("\\s+", " ").trim();
        if (q.length() > 100) {
            q = q.replace("단계별로 안내해 주세요.", "안내해 주세요.");
            q = q.replace("단계별로 알려주세요.", "알려주세요.");
            q = q.replace("초보자도 이해되게 설명해 주세요.", "설명해 주세요.");
            q = q.replace("비교해서 안내해 주세요.", "안내해 주세요.");
        }
        if (q.length() > 100) {
            q = q.substring(0, 100).trim();
            if (q.endsWith("·") || q.endsWith(",") || q.endsWith("(")) {
                q = q.substring(0, q.length() - 1).trim();
            }
        }
        String[] pads = {
            " GNB 메뉴·탭·카드 경로를 알려주세요.",
            " 데이터랩 화면 경로를 알려주세요.",
            " (메뉴 안내)"
        };
        int padIdx = 0;
        while (q.length() < 80 && padIdx < pads.length) {
            String pad = pads[padIdx++];
            if (q.length() + pad.length() <= 100) {
                q = q + pad;
            }
        }
        if (q.length() < 80) {
            String filler = " #" + (index + 1);
            if (q.length() + filler.length() <= 100) {
                q = q + filler;
            }
        }
        return q;
    }

    private static void validateQuestionLength(String question, int index) {
        int len = question.length();
        if (len < 80 || len > 100) {
            throw new IllegalStateException(
                    "Question #" + (index + 1) + " length " + len + " (expected 80-100): " + question);
        }
    }

    private static String empty(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}