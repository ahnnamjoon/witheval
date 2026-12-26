package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import org.junit.jupiter.api.Test;

class OpenAiJudgeServiceReferenceTest {

    @Test
    void judgeIncludesReferenceSimilarityWhenGoldenAnswerPresent() {
        WithEvalProperties props = new WithEvalProperties();
        var dim = new WithEvalProperties.Dimension();
        dim.setCode(OpenAiJudgeService.REFERENCE_SIMILARITY_CODE);
        dim.setName("참조 답변 유사도");
        props.getEvaluation().setDimensions(List.of(dim));

        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.MENU_GUIDANCE);
        tc.setQuestion("서울 관광객 수는 빅데이터에서 어느 메뉴인가요?");
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("이동통신");
        tc.setDatalabCard("지역별 방문자수");
        tc.setReferenceAnswer(
                "GNB 「빅데이터」> 「이동통신」> 「지역별 방문자수」 화면에서 서울 지역 지표를 확인하면 됩니다.");

        String answer =
                "빅데이터 메뉴의 이동통신 탭에서 지역별 방문자수를 보시면 서울 관광객 수를 확인할 수 있습니다.";

        OpenAiJudgeService service = new OpenAiJudgeService(props, new ObjectMapper());
        JudgeResult result = service.judge(tc, tc.getQuestion(), answer, 5000L);

        JudgeResult.DimensionVerdict sim = result.dimensions().stream()
                .filter(d -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(d.code()))
                .findFirst()
                .orElseThrow();
        assertNotNull(sim.score());
        assertTrue(sim.score() > 0, "expected non-zero overlap: " + sim.score());
        assertEquals("참조 답변 유사도", sim.name());
        assertTrue(sim.score() >= 70, "menu path should pass: " + sim.score());
    }

    @Test
    void menuGuidanceScoresOnMenuOnlyIgnoringWrongTab() {
        WithEvalProperties props = new WithEvalProperties();
        props.getEvaluation()
                .setDimensions(List.of(dim(OpenAiJudgeService.REFERENCE_SIMILARITY_CODE, "참조 답변 유사도")));

        TestCase tc = menuCase();
        String answer = "테마별 분석 > 이동통신 탭으로 가시면 됩니다.";

        OpenAiJudgeService service = new OpenAiJudgeService(props, new ObjectMapper());
        JudgeResult result = service.judge(tc, tc.getQuestion(), answer, 3000L);
        int score = similarityScore(result);
        assertTrue(score < 70, "wrong menu should fail even if tab words appear: score=" + score);
    }

    @Test
    void menuGuidancePassesWhenMenuMatchesWithoutTabOrCard() {
        WithEvalProperties props = new WithEvalProperties();
        props.getEvaluation()
                .setDimensions(List.of(dim(OpenAiJudgeService.REFERENCE_SIMILARITY_CODE, "참조 답변 유사도")));

        TestCase tc = menuCase();
        String answer = "GNB에서 빅데이터 메뉴로 들어가 조회하세요.";

        OpenAiJudgeService service = new OpenAiJudgeService(props, new ObjectMapper());
        JudgeResult result = service.judge(tc, tc.getQuestion(), answer, 3000L);
        assertTrue(similarityScore(result) >= 70);
    }

    @Test
    void generalUsesSemanticOverlapNotMenuPathAlone() {
        WithEvalProperties props = new WithEvalProperties();
        props.getEvaluation()
                .setDimensions(List.of(dim(OpenAiJudgeService.REFERENCE_SIMILARITY_CODE, "참조 답변 유사도")));

        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.GENERAL);
        tc.setQuestion("제주 관광 소비 추이 알려줘");
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("신용카드");
        tc.setReferenceAnswer(
                "제주 관광 소비 추이는 신용카드 빅데이터에서 월별로 확인할 수 있습니다.");

        String menuOnly = "빅데이터 메뉴의 신용카드 탭으로 이동하세요.";
        String semantic = "제주 관광 소비 추이를 신용카드 데이터에서 월별로 볼 수 있습니다.";

        OpenAiJudgeService service = new OpenAiJudgeService(props, new ObjectMapper());
        int menuScore = similarityScore(service.judge(tc, tc.getQuestion(), menuOnly, 3000L));
        int semanticScore = similarityScore(service.judge(tc, tc.getQuestion(), semantic, 3000L));
        assertTrue(semanticScore > menuScore, "semantic=" + semanticScore + " menuOnly=" + menuScore);
        assertTrue(semanticScore >= 70);
    }

    @Test
    void menuGuidanceIgnoresMissingExtraWordingWhenPathMatches() {
        WithEvalProperties props = new WithEvalProperties();
        props.getEvaluation()
                .setDimensions(List.of(dim(OpenAiJudgeService.REFERENCE_SIMILARITY_CODE, "참조 답변 유사도")));

        TestCase tc = menuCase();
        String answer = "빅데이터 > 이동통신 > 지역별 방문자수 로 가세요.";

        OpenAiJudgeService service = new OpenAiJudgeService(props, new ObjectMapper());
        JudgeResult result = service.judge(tc, tc.getQuestion(), answer, 3000L);
        int score = similarityScore(result);
        assertTrue(score >= 90, "score=" + score);
    }

    @Test
    void dataDownloadRequiresCardMatch() {
        WithEvalProperties props = new WithEvalProperties();
        props.getEvaluation()
                .setDimensions(List.of(dim(OpenAiJudgeService.REFERENCE_SIMILARITY_CODE, "참조 답변 유사도")));

        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.DATA_DOWNLOAD);
        tc.setQuestion("서울 방문자수 다운로드");
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("이동통신");
        tc.setDatalabCard("지역별 방문자수");
        tc.setReferenceAnswer("지역별 방문자수 카드에서 CSV 다운로드");

        String wrongCard = "빅데이터 이동통신 탭의 연령별 방문자수에서 받으세요.";
        OpenAiJudgeService service = new OpenAiJudgeService(props, new ObjectMapper());
        JudgeResult wrong = service.judge(tc, tc.getQuestion(), wrongCard, 3000L);
        assertTrue(similarityScore(wrong) < 70, "wrong card should fail: " + similarityScore(wrong));

        String rightCard = "이동통신 지역별 방문자수 화면에서 다운로드하세요.";
        JudgeResult right = service.judge(tc, tc.getQuestion(), rightCard, 3000L);
        assertTrue(similarityScore(right) >= 70, "right card should pass: " + similarityScore(right));
    }

    private static TestCase menuCase() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.MENU_GUIDANCE);
        tc.setQuestion("서울 관광객 수는 빅데이터에서 어느 메뉴인가요?");
        tc.setDatalabMenu("빅데이터");
        tc.setDatalabTab("이동통신");
        tc.setDatalabCard("지역별 방문자수");
        tc.setReferenceAnswer("빅데이터 > 이동통신 > 지역별 방문자수");
        return tc;
    }

    private static WithEvalProperties.Dimension dim(String code, String name) {
        var d = new WithEvalProperties.Dimension();
        d.setCode(code);
        d.setName(name);
        return d;
    }

    private static int similarityScore(JudgeResult result) {
        return result.dimensions().stream()
                .filter(d -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(d.code()))
                .findFirst()
                .orElseThrow()
                .score();
    }
}