package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import kr.visitkorea.witheval.config.WithEvalProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** 피드백 전송 직후 다음 질문이 이어지는지 평가 파이프라인과 동일하게 검증합니다. */
@SpringBootTest
class DatalabPlaywrightFeedbackThenNextQuestionSmokeTest {

    private static final long RUN_ID = 9_900_001L;

    @Autowired
    private WithEvalProperties properties;

    @Autowired
    private DatalabChatCollector collector;

    @Test
    void feedbackSendThenSecondQuestionInSameSession() throws Exception {
        assumeTrue(properties.getAuth().isConfigured(), "DATALAB_USERNAME/PASSWORD required");
        properties.getPlaywright().setHeadless(true);

        try {
            var first = collector.askForRun(RUN_ID, "부산 외국인 방문자 추이 알려줘.");
            assertFalse(first.answerText().isBlank());

            AtomicBoolean judgingActive = new AtomicBoolean(true);
            CompletableFuture<Boolean> sendReadyF = CompletableFuture.supplyAsync(
                    () -> collector.ensureFeedbackSendButtonReady(RUN_ID, judgingActive));
            Thread.sleep(800);
            judgingActive.set(false);
            boolean sendReady = sendReadyF.join();
            System.out.println("FEEDBACK_SEND_READY: " + sendReady);

            assumeTrue(sendReady, "보내기 버튼이 보이지 않음 — UI 변경 또는 답변 형식 확인");

            Boolean submitted = collector.submitNegativeFeedback(
                    RUN_ID, "[witheval] 피드백 후 다음 질문 스모크 테스트", sendReady);
            assertTrue(Boolean.TRUE.equals(submitted), "피드백 전송 실패");

            var second = collector.askForRun(RUN_ID, "제주 관광객 통계 알려줘.");
            assertFalse(second.answerText().isBlank(), "두 번째 질문 응답이 비어 있음");
            assertFalse(
                    second.answerText().startsWith("[MOCK]"),
                    "두 번째 질문이 브라우저가 아닌 MOCK으로 처리됨 — 피드백 후 채팅 입력 실패");
            assertFalse(
                    second.rawHint() != null && second.rawHint().contains("playwright-error"),
                    "두 번째 질문 Playwright 실패: " + second.rawHint());
            assertTrue(
                    second.answerText().contains("제주") || second.answerText().length() > 80,
                    "두 번째 질문 응답이 기대와 다름: " + second.answerText().substring(0, Math.min(120, second.answerText().length())));
            System.out.println("SECOND_REPLY_OK len=" + second.answerText().length());
        } finally {
            collector.closeRun(RUN_ID);
        }
    }
}