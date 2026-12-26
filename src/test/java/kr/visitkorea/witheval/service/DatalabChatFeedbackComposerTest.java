package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import org.junit.jupiter.api.Test;

class DatalabChatFeedbackComposerTest {

    @Test
    void prefersMenuAndMetricCardWithoutTabName() {
        TestCase tc = new TestCase();
        tc.setDatalabMenu("지역별 관광현황");
        tc.setDatalabTab("관광객 수");
        tc.setDatalabCard("방문자 거주지 분포");

        var verdict = new JudgeResult.DimensionVerdict(
                OpenAiJudgeService.REFERENCE_SIMILARITY_CODE,
                "참조 답변 유사도",
                42,
                false,
                "카드 명칭이 다릅니다.");

        String msg = DatalabChatFeedbackComposer.forLowSimilarity(tc, QuestionIntentKind.MENU_GUIDANCE, verdict);

        assertTrue(msg.contains("지역별 관광현황 > 관광객 수 메뉴에"));
        assertTrue(msg.contains("방문자 거주지 분포"));
        assertTrue(msg.contains("안내해주세요"));
        assertFalse(msg.contains("참조 유사도"));
        assertFalse(msg.contains("「"));
    }

    @Test
    void bigDataExampleUsesExpectedMetricInNaturalPhrase() {
        TestCase tc = new TestCase();
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("이동통신");
        tc.setDatalabCard("지역별 방문자수");
        tc.setExpectedMetric("관광객 수");

        var verdict = new JudgeResult.DimensionVerdict(
                OpenAiJudgeService.REFERENCE_SIMILARITY_CODE,
                "참조 답변 유사도",
                20,
                false,
                "메뉴 경로 불일치");

        String msg = DatalabChatFeedbackComposer.forLowSimilarity(tc, QuestionIntentKind.MENU_GUIDANCE, verdict);

        assertTrue(msg.contains("빅데이터 > 이동통신 > 지역별 방문자수 메뉴에 관광객 수 를 안내해주세요"));
    }

    @Test
    void downloadIntentFeedbackPhrase() {
        TestCase tc = new TestCase();
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("이동통신");
        tc.setDatalabCard("지역별 방문자수");
        tc.setExpectedMetric("관광객 수");

        String msg = DatalabChatFeedbackComposer.forLowSimilarity(tc, QuestionIntentKind.DATA_DOWNLOAD, null);

        assertTrue(msg.contains("다운로드"));
        assertTrue(msg.contains("빅데이터 > 이동통신 > 지역별 방문자수"));
    }

    @Test
    void highSimilarityUsesFixedPraisePhrase() {
        assertTrue(DatalabChatFeedbackComposer.forHighSimilarity().contains("정확한 답변"));
    }

    @Test
    void clipsToMaxLength() {
        String longText = "가".repeat(250);
        String clipped = DatalabChatFeedbackComposer.clip(longText, 100);
        assertTrue(clipped.length() <= 100);
    }
}