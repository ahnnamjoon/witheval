package kr.visitkorea.witheval.service;

import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;

/** 질문·카테고리·Judge 컨텍스트로 메뉴 안내 vs 데이터 다운로드 의도를 추정합니다. */
final class QuestionIntentResolver {

    private QuestionIntentResolver() {}

    static QuestionIntentKind resolve(TestCase testCase, String question) {
        if (testCase != null && testCase.getCategory() == TestCaseCategory.MENU_GUIDANCE) {
            return QuestionIntentKind.MENU_GUIDANCE;
        }
        if (testCase != null && testCase.getCategory() == TestCaseCategory.DATA_DOWNLOAD) {
            return QuestionIntentKind.DATA_DOWNLOAD;
        }
        String q = question == null ? "" : question.strip();
        String ctx = testCase != null && testCase.getJudgeContext() != null
                ? testCase.getJudgeContext()
                : "";
        boolean wantsMenu = mentionsMenuIntent(q) || mentionsMenuIntent(ctx);
        boolean wantsDownload = mentionsDownloadIntent(q) || mentionsDownloadIntent(ctx);
        if (wantsMenu && wantsDownload) {
            return QuestionIntentKind.MIXED;
        }
        if (wantsDownload) {
            return QuestionIntentKind.DATA_DOWNLOAD;
        }
        if (wantsMenu) {
            return QuestionIntentKind.MENU_GUIDANCE;
        }
        if (testCase != null && testCase.getCategory() == TestCaseCategory.DATA_DOWNLOAD) {
            return QuestionIntentKind.DATA_DOWNLOAD;
        }
        return QuestionIntentKind.MENU_GUIDANCE;
    }

    private static boolean mentionsMenuIntent(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String t = text.toLowerCase();
        return containsAny(
                t,
                "메뉴",
                "경로",
                "어디",
                "gnb",
                "화면",
                "들어가",
                "안내",
                "위치",
                "탭",
                "카드");
    }

    private static boolean mentionsDownloadIntent(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String t = text.toLowerCase();
        return containsAny(
                t,
                "다운로드",
                "받아",
                "받을",
                "파일",
                "엑셀",
                "xlsx",
                "csv",
                "추출",
                "내려받",
                "다운");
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