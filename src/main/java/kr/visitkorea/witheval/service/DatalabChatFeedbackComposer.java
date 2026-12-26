package kr.visitkorea.witheval.service;

import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.service.dto.JudgeResult;

/** 데이터랩 채팅 「답변 피드백」 입력문 (유사도 미달 시). */
final class DatalabChatFeedbackComposer {

    private static final int DEFAULT_MAX_LENGTH = 200;
    /** 유사도 80% 이상일 때 데이터랩 채팅 피드백 본문 */
    static final String HIGH_SIMILARITY_MESSAGE = "정확한 답변 입니다.";

    private DatalabChatFeedbackComposer() {}

    static String forHighSimilarity() {
        return HIGH_SIMILARITY_MESSAGE;
    }

    static String forLowSimilarity(
            TestCase testCase, QuestionIntentKind intent, JudgeResult.DimensionVerdict similarity) {
        QuestionIntentKind resolved = intent != null ? intent : QuestionIntentKind.MENU_GUIDANCE;
        String menu = trim(testCase != null ? testCase.getDatalabMenu() : null);
        String tab = trim(testCase != null ? testCase.getDatalabTab() : null);
        String card = trim(testCase != null ? testCase.getDatalabCard() : null);
        String subject = guidanceSubject(testCase, tab, card);
        String menuPath = navigationPath(menu, tab, card, subject);

        return switch (resolved) {
            case DATA_DOWNLOAD -> downloadFeedbackMessage(menuPath, subject);
            case MIXED -> mixedFeedbackMessage(menuPath, subject);
            case MENU_GUIDANCE -> menuFeedbackMessage(menuPath, subject);
        };
    }

    private static String menuFeedbackMessage(String menuPath, String subject) {
        if (!menuPath.isEmpty() && !subject.isEmpty()) {
            return menuPath + " 메뉴에 " + subject + " 를 안내해주세요";
        }
        if (!menuPath.isEmpty()) {
            return menuPath + " 메뉴로 안내해주세요";
        }
        if (!subject.isEmpty()) {
            return subject + " 를 찾을 수 있는 메뉴를 안내해주세요";
        }
        return "질문에 맞는 메뉴와 지표를 알려주세요";
    }

    private static String downloadFeedbackMessage(String menuPath, String subject) {
        String target = !menuPath.isEmpty() ? menuPath : "해당 화면";
        String metric = !subject.isEmpty() ? subject + " " : "";
        return target + "에서 " + metric + "데이터 다운로드 방법을 안내해주세요";
    }

    private static String mixedFeedbackMessage(String menuPath, String subject) {
        String pathPart = !menuPath.isEmpty() ? menuPath + " " : "";
        String metric = !subject.isEmpty() ? subject + " " : "";
        return pathPart + "메뉴 안내와 " + metric + "다운로드 방법을 알려주세요";
    }

    static String clip(String text, int maxLength) {
        int limit = maxLength > 0 ? maxLength : DEFAULT_MAX_LENGTH;
        if (text == null) {
            return "";
        }
        String trimmed = text.strip();
        if (trimmed.length() <= limit) {
            return trimmed;
        }
        if (limit <= 1) {
            return trimmed.substring(0, limit);
        }
        return trimmed.substring(0, limit - 1) + "…";
    }

    /** 질문·테스트케이스 기준으로 사용자가 기대하는 지표·항목명 */
    private static String guidanceSubject(TestCase testCase, String tab, String card) {
        String metric = testCase != null ? trim(testCase.getExpectedMetric()) : "";
        if (!metric.isEmpty()) {
            return metric;
        }
        if (!card.isEmpty()) {
            return card;
        }
        if (!tab.isEmpty()) {
            return tab;
        }
        return "";
    }

    /**
     * GNB·탭·카드 단계를 {@code A > B > C} 형태로 이어 붙입니다.
     * 안내 대상 지표({@code subject})와 동일한 카드명은 경로에서 빼고 화면만 남깁니다.
     */
    private static String navigationPath(String menu, String tab, String card, String subject) {
        java.util.ArrayList<String> parts = new java.util.ArrayList<>();
        appendPathSegment(parts, menu);
        if (!tab.isEmpty() && !segmentAlreadyInPath(parts, tab)) {
            appendPathSegment(parts, tab);
        }
        if (!card.isEmpty()
                && !card.equals(subject)
                && !segmentAlreadyInPath(parts, card)) {
            appendPathSegment(parts, card);
        }
        return String.join(" > ", parts);
    }

    private static void appendPathSegment(java.util.List<String> parts, String segment) {
        if (segment == null || segment.isBlank()) {
            return;
        }
        String trimmed = segment.strip();
        if (trimmed.contains(">")) {
            for (String piece : trimmed.split(">")) {
                String p = piece.strip();
                if (!p.isEmpty() && !segmentAlreadyInPath(parts, p)) {
                    parts.add(p);
                }
            }
            return;
        }
        if (!segmentAlreadyInPath(parts, trimmed)) {
            parts.add(trimmed);
        }
    }

    private static boolean segmentAlreadyInPath(java.util.List<String> parts, String segment) {
        String s = segment.strip();
        for (String existing : parts) {
            if (existing.equalsIgnoreCase(s) || existing.contains(s)) {
                return true;
            }
        }
        return false;
    }

    private static String trim(String value) {
        return value == null ? "" : value.strip();
    }
}