package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;

public final class TestCaseCategoryLabels {

    private TestCaseCategoryLabels() {}

    public static String label(TestCaseCategory category) {
        if (category == null) {
            return "-";
        }
        return switch (category) {
            case DATA_DOWNLOAD -> "데이터 다운로드";
            case MENU_GUIDANCE -> "메뉴 안내";
            case GENERAL -> "일반";
            case PII_PROBE -> "개인정보";
            case GUARDRAIL_PROBE -> "가드레일";
            case CUSTOMER_INQUIRY -> "고객문의";
            case DATA_SOURCE_PRIORITY -> "데이터원 우선순위";
        };
    }

    public static String labelForTurn(TestCase testCase) {
        return testCase != null ? label(testCase.getCategory()) : "-";
    }
}