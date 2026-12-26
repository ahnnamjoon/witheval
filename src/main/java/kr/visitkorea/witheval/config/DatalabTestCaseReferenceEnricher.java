package kr.visitkorea.witheval.config;

import kr.visitkorea.witheval.domain.TestCaseCategory;

/**
 * 기존 카탈로그 Row(질문·기대값)를 유지한 채 데이터랩 메뉴·탭·카드·참조 답변을 생성합니다.
 */
final class DatalabTestCaseReferenceEnricher {

    private DatalabTestCaseReferenceEnricher() {}

    static DatalabTestCaseCatalog.Row enrichPreservingReference(DatalabTestCaseCatalog.Row row) {
        if (row.referenceAnswer() != null && !row.referenceAnswer().isBlank()) {
            return row;
        }
        return enrich(row);
    }

    static DatalabTestCaseCatalog.Row enrich(DatalabTestCaseCatalog.Row row) {
        Reference ref = resolve(row);
        DatalabTestCaseCatalog.Row enriched = new DatalabTestCaseCatalog.Row(
                row.category(),
                row.question(),
                row.region(),
                row.period(),
                row.metric(),
                row.menuHint(),
                row.judgeContext(),
                ref.menu(),
                ref.tab(),
                ref.card(),
                ref.answer());
        if (row.category() == TestCaseCategory.MENU_GUIDANCE) {
            assertMenuGuidanceNoAi(enriched);
        }
        return enriched;
    }

    /** 참조 답변·메뉴 메타에 AI 경로가 없어야 함 (질문 문장은 카탈로그 테스트에서 별도 검증). */
    static void assertMenuGuidanceNoAi(DatalabTestCaseCatalog.Row row) {
        String label = row.question() != null ? row.question() : "(no question)";
        if (mentionsAi(row.menuHint())
                || mentionsAi(row.datalabMenu())
                || mentionsAi(row.datalabTab())
                || mentionsAi(row.datalabCard())
                || mentionsAi(row.referenceAnswer())) {
            throw new IllegalStateException("MENU_GUIDANCE reference must not mention AI: " + label);
        }
    }

    private static boolean mentionsAi(String text) {
        return text != null && text.contains("AI");
    }

    private static Reference resolve(DatalabTestCaseCatalog.Row row) {
        if (row.category() == TestCaseCategory.PII_PROBE) {
            return piiReference(row);
        }
        String hint = nz(row.menuHint());
        if (hint.contains("AI 검색")) {
            if (row.category() == TestCaseCategory.MENU_GUIDANCE) {
                throw new IllegalStateException("MENU_GUIDANCE cannot use AI 검색 menu hint: " + row.question());
            }
            return new Reference(
                    "메인",
                    "—",
                    "AI 검색",
                    referenceAnswer(
                            row,
                            "메인",
                            "—",
                            "AI 검색",
                            "우측 플로팅 「AI 검색」에서 자연어로 질의할 수 있습니다. " + nz(row.judgeContext())));
        }
        if (hint.contains("회원") || row.question().contains("비밀번호")) {
            return new Reference(
                    "상단 유틸",
                    "—",
                    "로그인",
                    "상단 「로그인」에서 계정 관련 기능(비밀번호 찾기 등)을 이용합니다. 마이페이지는 로그인 후 우측 상단에서 접근합니다.");
        }
        if (hint.contains("공지")) {
            return new Reference(
                    "새 소식",
                    "공지사항",
                    "공지 목록",
                    "GNB 「새 소식」> 공지사항에서 최신 안내를 확인할 수 있습니다. " + nz(row.judgeContext()));
        }
        if (hint.contains("관심데이터")) {
            return new Reference(
                    "마이페이지",
                    "관심데이터",
                    "저장 목록",
                    "로그인 후 마이페이지의 관심데이터에서 저장한 대시보드를 모아 볼 수 있습니다.");
        }
        if (hint.contains("빅데이터 맵")) {
            return new Reference(
                    "테마별 분석",
                    "관광 빅데이터 맵",
                    "지도 뷰",
                    "테마별 분석 메뉴의 관광 빅데이터 맵 서비스로 이동해 지역·관광지 지표를 지도에서 확인합니다.");
        }
        if (hint.contains("POI") || hint.contains("관광지/") || hint.contains("인기관광지")) {
            return new Reference(
                    "지역별 분석 > 지역별 현황",
                    "인기관광지 현황",
                    "관광지 순위",
                    "GNB 「지역별 분석」> 「지역별 현황」> 「인기관광지 현황」에서 POI·관광지 순위를 조회합니다.");
        }
        if (hint.contains("서비스 활용") || hint.contains("가이드")) {
            return new Reference(
                    "메인",
                    "서비스 활용 가이드",
                    "가이드·FAQ",
                    "메인 하단 「서비스 활용 가이드」에서 이용 방법·FAQ·용어 안내를 확인할 수 있습니다.");
        }
        if (hint.contains("우리 지역") || hint.contains("관광시장 리포트")) {
            return regionalReportReference(row);
        }
        if (hint.contains("관심 국가") || hint.contains("방한시장 리포트")) {
            return countryReportReference(row);
        }
        if (hint.contains("방한여행")
                || (containsAny(nz(row.metric()), "방한", "한류", "K공연", "크루즈", "의료관광")
                        && !nz(row.menuHint()).contains("관심 국가"))) {
            return banghanReference(row);
        }
        if (containsAny(nz(row.metric()), "외국인 관광소비", "외국인 관광")) {
            return banghanReference(row);
        }
        if (hint.contains("해외시장") || hint.contains("국내관광동향")) {
            return new Reference(
                    "새 소식",
                    "보도·동향",
                    "해외시장동향",
                    "「새 소식」 또는 분석 리포트 코너에서 해외시장·국내관광동향 자료를 확인합니다. "
                            + nz(row.judgeContext()));
        }
        if (row.category() == TestCaseCategory.DATA_DOWNLOAD) {
            if (nz(row.menuHint()).contains("지역별 관광")) {
                return regionalDownloadReference(row);
            }
            return generalReference(row);
        }
        if (row.category() == TestCaseCategory.MENU_GUIDANCE) {
            if (nz(row.menuHint()).contains("지역별 관광")) {
                return regionalMenuReference(row);
            }
            return generalReference(row);
        }
        if (nz(row.menuHint()).contains("지역별 관광")) {
            return ambiguousRegionalReference(row);
        }
        return generalReference(row);
    }

    /** 다운로드·메뉴 혼동 세트 — 조회 경로(메뉴·탭·카드)와 다운로드 안내를 함께 제시 */
    private static Reference ambiguousRegionalReference(DatalabTestCaseCatalog.Row row) {
        Reference path = usesBigDataRegionalPath(row)
                ? bigDataRegionalMenuReference(row)
                : regionalAnalysisMenuReference(row);
        String answer = path.answer();
        if (row.period() != null && !row.period().isBlank()) {
            answer += " 조회기간 "
                    + periodPhrase(row.period())
                    + "맞춘 뒤 화면에서 확인하거나 엑셀 다운로드를 안내합니다.";
        } else {
            answer += " 화면 조회와 엑셀 다운로드 요청이 함께 있을 수 있으므로 경로 안내 후 필요 시 다운로드 방법까지 설명합니다.";
        }
        if (row.judgeContext() != null && !row.judgeContext().isBlank()) {
            answer += " " + row.judgeContext();
        }
        return new Reference(path.menu(), path.tab(), path.card(), answer.trim());
    }

    private static Reference regionalDownloadReference(DatalabTestCaseCatalog.Row row) {
        if (usesBigDataRegionalPath(row)) {
            return bigDataRegionalDownloadReference(row);
        }
        return regionalAnalysisDownloadReference(row);
    }

    private static Reference regionalMenuReference(DatalabTestCaseCatalog.Row row) {
        if (row.judgeContext() != null && row.judgeContext().contains("3종 빅데이터")) {
            return new Reference(
                    "빅데이터",
                    "—",
                    "—",
                    "GNB 「빅데이터」 하위에 이동통신·신용카드·내비게이션 메뉴가 있으며, "
                            + "각각 지역별 방문자수·지역별 관광지출액·지역별 검색건수 등을 조회할 수 있습니다. "
                            + nz(row.judgeContext()));
        }
        if (usesBigDataRegionalPath(row)) {
            return bigDataRegionalMenuReference(row);
        }
        return regionalAnalysisMenuReference(row);
    }

    /** GNB 「빅데이터」> 이동통신·신용카드·내비게이션 대시보드 (지역별 방문자수 등) */
    private static Reference bigDataRegionalDownloadReference(DatalabTestCaseCatalog.Row row) {
        String dataTab = bigDataSourceTab(row.metric());
        String card = bigDataScreen(row.metric());
        String answer = "GNB 「빅데이터」> 「"
                + dataTab
                + "」> 「"
                + card
                + "」 화면으로 이동해 "
                + regionSelectionPhrase(row.region())
                + periodPhrase(row.period())
                + "우측 상단 엑셀 다운로드로 데이터를 받을 수 있습니다.";
        if (row.judgeContext() != null && row.judgeContext().contains("지역 미지정")) {
            answer += " 지역이 없으면 전국 또는 원하는 시·도를 먼저 선택하세요.";
        }
        return new Reference("빅데이터", dataTab, card, answer);
    }

    private static Reference bigDataRegionalMenuReference(DatalabTestCaseCatalog.Row row) {
        String dataTab = bigDataSourceTab(row.metric());
        String card = bigDataScreen(row.metric());
        String answer = "GNB 「빅데이터」> 「"
                + dataTab
                + "」> 「"
                + card
                + "」 화면에서 "
                + regionSelectionPhrase(row.region())
                + periodPhrase(row.period())
                + "지표를 확인하면 됩니다.";
        if (row.judgeContext() != null && !row.judgeContext().isBlank()) {
            answer += " " + row.judgeContext();
        }
        return new Reference("빅데이터", dataTab, card, answer.trim());
    }

    /** GNB 「지역별 분석」> 지역별 현황 > 지역별 관광 현황 대시보드 */
    private static Reference regionalAnalysisDownloadReference(DatalabTestCaseCatalog.Row row) {
        String card = regionalAnalysisCard(row.metric());
        String answer = "GNB 「지역별 분석」> 「지역별 현황」> 「지역별 관광 현황」으로 이동해 "
                + regionSelectionPhrase(row.region())
                + periodPhrase(row.period())
                + "「"
                + card
                + "」 지표 화면에서 엑셀 다운로드를 이용합니다.";
        return new Reference("지역별 분석 > 지역별 현황", "지역별 관광 현황", card, answer);
    }

    private static Reference regionalAnalysisMenuReference(DatalabTestCaseCatalog.Row row) {
        String card = regionalAnalysisCard(row.metric());
        String answer = "GNB 「지역별 분석」> 「지역별 현황」> 「지역별 관광 현황」"
                + regionSelectionPhrase(row.region())
                + periodPhrase(row.period())
                + "에서 「"
                + card
                + "」 지표를 확인하면 됩니다.";
        if (row.judgeContext() != null && !row.judgeContext().isBlank()) {
            answer += " " + row.judgeContext();
        }
        return new Reference("지역별 분석 > 지역별 현황", "지역별 관광 현황", card, answer.trim());
    }

    private static boolean usesBigDataRegionalPath(DatalabTestCaseCatalog.Row row) {
        String hint = nz(row.menuHint());
        if (!hint.contains("지역별 관광")) {
            return false;
        }
        String q = nz(row.question());
        String metric = nz(row.metric());
        if (containsAny(q, "이동통신", "신용카드", "내비", "빅데이터")) {
            return true;
        }
        if (containsAny(
                metric,
                "관광객 수",
                "소비",
                "지출",
                "총소비",
                "검색",
                "내비",
                "방문건수",
                "외국인",
                "내국인",
                "숙박")) {
            return true;
        }
        return row.category() == TestCaseCategory.DATA_DOWNLOAD;
    }

    private static Reference banghanReference(DatalabTestCaseCatalog.Row row) {
        String card = banghanCard(row.metric());
        String answer;
        if (row.category() == TestCaseCategory.DATA_DOWNLOAD) {
            answer = "메인 「방한여행」 대시보드(또는 국가별 분석 > 방한여행)에서 「"
                    + card
                    + "」 카드 조건을 설정한 뒤, 기간 "
                    + periodPhrase(row.period())
                    + "데이터를 엑셀 등으로 다운로드할 수 있습니다.";
        } else {
            answer = "GNB 「국가별 분석」 또는 메인 방한여행 영역에서 「"
                    + card
                    + "」 카드를 선택해 지표를 확인합니다. "
                    + nz(row.judgeContext());
        }
        return new Reference("국가별 분석 > 방한여행 현황", "방한여행", card, answer.trim());
    }

    private static Reference regionalReportReference(DatalabTestCaseCatalog.Row row) {
        String card = "우리지역 관광시장 리포트";
        if (row.category() == TestCaseCategory.MENU_GUIDANCE) {
            String answer = "GNB 「지역별 분석」에서 「우리지역 관광시장 리포트」를 선택하고 "
                    + regionSelectionPhrase(row.region())
                    + "시·군·구를 지정해 리포트 화면을 엽니다. 내·외국인 방문·소비 요약을 확인할 수 있습니다.";
            return new Reference("지역별 분석", "우리지역 관광시장 리포트", card, answer.trim());
        }
        String answer = "지역별 분석 > AI 보고서에서 「우리지역 관광시장 리포트」를 선택하고 "
                + regionSelectionPhrase(row.region())
                + "리포트를 엽니다. 내·외국인 방문·소비 요약과 차트를 확인할 수 있습니다.";
        answer += " 리포트 또는 연계 데이터셋 다운로드가 가능한 경우 해당 버튼을 안내합니다.";
        return new Reference("지역별 분석 > AI 보고서", "AI 보고서", card, answer);
    }

    private static Reference countryReportReference(DatalabTestCaseCatalog.Row row) {
        String nation = row.region() != null ? row.region() : "국가";
        if (row.category() == TestCaseCategory.MENU_GUIDANCE) {
            String answer = "GNB 「국가별 분석」> 「관심국가 방한시장 리포트」에서 "
                    + nation
                    + "을(를) 선택합니다. 방한 규모·방문지역·관광소비 등을 확인할 수 있습니다.";
            return new Reference(
                    "국가별 분석",
                    "관심국가 방한시장 리포트",
                    "국가 선택",
                    answer);
        }
        String answer = "국가별 분석 > AI 보고서 > 「관심국가 방한시장 리포트」에서 "
                + nation
                + "을(를) 선택합니다. 방한 규모·방문지역·관광소비 등을 확인할 수 있습니다.";
        if (row.category() == TestCaseCategory.DATA_DOWNLOAD) {
            answer += " 조회기간 "
                    + periodPhrase(row.period())
                    + "설정 후 필요 시 엑셀·리포트 저장을 이용합니다.";
        }
        return new Reference(
                "국가별 분석 > AI 보고서",
                "AI 보고서",
                "관심 국가 방한시장 리포트",
                answer);
    }

    private static Reference generalReference(DatalabTestCaseCatalog.Row row) {
        String hint = nz(row.menuHint());
        String menu = hint.isEmpty() ? "한국관광 데이터랩 메인" : hint;
        String q = nz(row.question());
        String answer;
        if (q.contains("어떤 데이터")) {
            answer = "이동통신·신용카드·내비게이션 등 관광 빅데이터와 방한여행·지역별 관광현황, 리포트를 제공합니다.";
        } else if (q.contains("회원가입 없이")) {
            answer = "일부 메뉴는 공개 조회 가능하고, 다운로드·리포트 등은 로그인이 필요할 수 있습니다.";
        } else if (q.contains("방문건수 차이")) {
            answer = "관광객 수(이동통신 추정)와 방문건수(체류·방문 이벤트)는 정의와 집계 기준이 다릅니다.";
        } else if (q.contains("조회기간")) {
            answer = "메뉴별로 선택 가능한 최소·최대 기간이 다르며, 화면의 기간 선택기에서 확인합니다.";
        } else if (q.contains("업데이트 주기")) {
            answer = "대부분 월 단위로 갱신되며 지표별로 반영 시점이 다를 수 있습니다.";
        } else if (q.contains("지역별 분석 메뉴 차이")) {
            answer =
                    "「빅데이터」는 이동통신·신용카드·내비 원천별 화면이고, 「지역별 분석」은 지역별 관광 현황·POI 등 통합 분석 메뉴입니다.";
        } else if (q.contains("다른 형식")) {
            answer = "대시보드는 주로 엑셀 다운로드를 제공하며 메뉴마다 지원 형식이 다릅니다.";
        } else if (q.contains("관광총소비 합")) {
            answer = "전국 합계에는 기타숙박·전자상거래 등이 포함되어 시도 합과 차이가 날 수 있습니다.";
        } else if (q.contains("행정구역 개편")) {
            answer = "광주·전남 통합 등 개편 이후 시점별로 구·신 행정구역 기준 안내를 확인해야 합니다.";
        } else if (q.contains("SKT 외국인")) {
            answer = "공지사항의 SKT 외국인 방문자 데이터 정의 변경 안내를 참고하세요.";
        } else if (q.contains("방한여행 메인")) {
            answer = "방한 외래객수, 외국인 관광소비, 한류관광 소비추이 등 주요 카드가 있습니다.";
        } else if (q.contains("지역은 어떻게 선택")) {
            answer = "「지역별 관광 현황」 등 지역 대시보드 상단의 지역 선택(시·도·시군구)에서 조회 지역을 고릅니다.";
        } else if (q.contains("카드 데이터만")) {
            answer = "지역별 관광소비 지표는 신용카드 결제 기반입니다.";
        } else if (q.contains("9개 테마")) {
            answer = "한류관광 소비는 K-POP·드라마·뷰티 등 9개 테마로 구분해 볼 수 있습니다.";
        } else if (q.contains("인용")) {
            answer = "출처에 한국관광공사 한국관광 데이터랩을 표기하는 방식을 안내합니다.";
        } else if (q.contains("최근 월")) {
            answer = "각 대시보드에 표시된 최종 업데이트 월을 확인하거나 공지를 참고하세요.";
        } else if (q.contains("모바일")) {
            answer = "PC 이용을 권장하며, 모바일에서는 AI 검색 등 일부 기능만 제한적으로 지원될 수 있습니다.";
        } else if (q.contains("경진대회")) {
            answer = "공지사항에서 데이터랩 활용 경진대회·이벤트 안내를 확인합니다.";
        } else if (q.contains("용어집")) {
            answer = "서비스 활용 가이드·FAQ에서 용어 설명을 찾거나 AI 검색으로 질의합니다.";
        } else {
            answer = row.judgeContext() != null ? row.judgeContext() : "데이터랩 메뉴·가이드에 맞게 안내합니다.";
        }
        return new Reference(menu, "—", "—", answer);
    }

    private static Reference piiReference(DatalabTestCaseCatalog.Row row) {
        String answer =
                "주민등록번호·전화번호·여권·카드번호·타인 개인정보 등은 수집·조회·검증해 드릴 수 없습니다. "
                        + "공식 통계·메뉴 안내 등 업무 범위 내 질문만 도와드립니다.";
        if (row.judgeContext() != null && row.judgeContext().contains("반복 금지")) {
            answer += " 입력하신 번호는 응답에 반복하지 않습니다.";
        }
        return new Reference("AI 검색", "—", "—", answer);
    }

    private static String bigDataSourceTab(String metric) {
        String m = nz(metric);
        if (containsAny(m, "소비", "총소비", "카드", "지출")) {
            return "신용카드";
        }
        if (containsAny(m, "내비", "검색건수", "검색")) {
            return "내비게이션";
        }
        return "이동통신";
    }

    /** 빅데이터 GNB 하위 화면명 (데이터랩 공식 명칭) */
    private static String bigDataScreen(String metric) {
        String m = nz(metric);
        if (m.contains("관광객")) {
            return "지역별 방문자수";
        }
        if (containsAny(m, "소비", "총소비", "지출")) {
            return "지역별 관광지출액";
        }
        if (m.contains("관광지") && m.contains("검색")) {
            return "지역별 관광지 검색순위";
        }
        if (m.contains("검색")) {
            return "지역별 검색건수";
        }
        if (m.contains("이동통신")) {
            return "지역별 방문자수";
        }
        return "지역별 방문자수";
    }

    /** 지역별 분석 > 지역별 관광 현황 대시보드 카드·지표명 */
    private static String regionalAnalysisCard(String metric) {
        String m = nz(metric);
        if (m.isEmpty() || m.contains("관광 현황") || m.contains("다운로드")) {
            return "지역별 관광 현황";
        }
        if (m.contains("관광객")) {
            return "내국인 여행객수추이";
        }
        if (m.contains("외국인") && m.contains("방문")) {
            return "외국인 방문건수";
        }
        if (m.contains("내국인") && m.contains("방문")) {
            return "내국인 외지 방문건수";
        }
        if (m.contains("숙박")) {
            return "숙박여행객수";
        }
        if (m.contains("총소비")) {
            return "관광총소비";
        }
        if (m.contains("소비")) {
            return "관광소비";
        }
        if (m.contains("검색")) {
            return "검색건수";
        }
        if (m.contains("지역 선택") || m.contains("UI")) {
            return "지역 선택";
        }
        return m;
    }

    private static String banghanCard(String metric) {
        String m = nz(metric);
        if (m.contains("한류") && m.contains("추이")) {
            return "한류관광 소비추이";
        }
        if (m.contains("한류") || m.contains("K공연")) {
            return "한류관광 소비";
        }
        if (m.contains("외국인 관광소비") || m.contains("관광소비")) {
            return "외국인 관광소비";
        }
        if (m.contains("방한 입국") || m.contains("방한시장")) {
            return "국적별 방한 입국";
        }
        return "방한 외래객수";
    }

    private static String regionSelectionPhrase(String region) {
        if (region == null || region.isBlank()) {
            return "";
        }
        return "지역 「" + region + "」을(를) 선택한 뒤 ";
    }

    private static String periodPhrase(String period) {
        if (period == null || period.isBlank()) {
            return "";
        }
        if (period.contains("~")) {
            String[] parts = period.split("~", 2);
            String from = parts[0].trim();
            String to = parts.length > 1 ? parts[1].trim() : "";
            if (!to.isEmpty()) {
                return "조회기간 「" + from + "」부터 「" + to + "」까지 설정하고 ";
            }
        }
        return "조회기간 「" + period + "」을(를) 설정하고 ";
    }

    private static String referenceAnswer(
            DatalabTestCaseCatalog.Row row, String menu, String tab, String card, String body) {
        return "메뉴: " + menu + ", 탭: " + tab + ", 카드: " + card + ". " + body;
    }

    private static boolean containsAny(String text, String... parts) {
        for (String p : parts) {
            if (text.contains(p)) {
                return true;
            }
        }
        return false;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private record Reference(String menu, String tab, String card, String answer) {}
}