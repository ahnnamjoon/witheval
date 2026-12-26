package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import java.util.List;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QuestionIntentFulfillmentServiceTest {

    private QuestionIntentFulfillmentService service;

    @BeforeEach
    void setUp() {
        WithEvalProperties props = new WithEvalProperties();
        props.getOpenai().setApiKey("");
        service = new QuestionIntentFulfillmentService(props, new com.fasterxml.jackson.databind.ObjectMapper());
    }

    @Test
    void intentScoreNotBelowReferenceSimilarity() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.DATA_DOWNLOAD);
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("신용카드");
        tc.setDatalabCard("지역별 관광지출액");

        JudgeResult judge = new JudgeResult(
                List.of(
                        new JudgeResult.DimensionVerdict(
                                OpenAiJudgeService.REFERENCE_SIMILARITY_CODE,
                                "참조 답변 유사도",
                                100,
                                true,
                                "일치"),
                        new JudgeResult.DimensionVerdict(
                                "DOWNLOAD_INTENT", "다운로드 요청 이해", 60, false, "다운로드 문구 부족")),
                80,
                false,
                "judge");

        JudgeResult.DimensionVerdict intent = service.deriveFromJudge(
                judge, tc, "다운로드 해줘", "빅데이터 신용카드 지역별 관광지출액 안내");

        assertEquals(100, intent.score());
        assertTrue(intent.passed());
    }

    @Test
    void downloadQuestionNeedsDownloadSignalsInAnswer() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.DATA_DOWNLOAD);
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabCard("지역별 방문자수");

        JudgeResult.DimensionVerdict good = service.evaluate(
                tc,
                "엑셀 다운로드 해줘",
                "빅데이터 이동통신 지역별 방문자수에서 엑셀 다운로드 버튼으로 받을 수 있습니다.");
        JudgeResult.DimensionVerdict weak = service.evaluate(
                tc, "엑셀 다운로드 해줘", "빅데이터 메뉴만 들어가 보세요.");

        assertTrue(good.score() >= 70);
        assertFalse(weak.passed());
    }
}