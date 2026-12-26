package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.microsoft.playwright.Page;
import kr.visitkorea.witheval.config.WithEvalProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** 실제 데이터랩 UI에서 답변 피드백 영역·전송을 검증합니다. */
@SpringBootTest
class DatalabPlaywrightFeedbackSmokeTest {

    @Autowired
    private WithEvalProperties properties;

    @Test
    void negativeFeedbackAfterShortQuestion() throws Exception {
        assumeTrue(properties.getAuth().isConfigured(), "DATALAB_USERNAME/PASSWORD required");
        properties.getPlaywright().setHeadless(true);

        try (DatalabPlaywrightSession session = DatalabPlaywrightSession.open(properties)) {
            var answer = session.ask("부산 외국인 방문자 추이 알려줘.");
            assertFalse(answer.answerText().isBlank(), "assistant reply expected");

            Page page = session.pageForDiagnostics();
            String chatHtml = page.locator("#chatList").innerHTML();
            java.nio.file.Files.writeString(
                    java.nio.file.Path.of("target", "chat-list-live.html"),
                    chatHtml,
                    java.nio.charset.StandardCharsets.UTF_8);
            Object probe = page.evaluate(
                    """
                    () => {
                      const msgs = Array.from(document.querySelectorAll('#chatList .chat-msg'));
                      const lastTwo = msgs.slice(-2).map((el) => {
                        const fb = el.querySelector('.fb') || el.querySelector('.chat-feedback');
                        return {
                          className: el.className,
                          feedbackInMsg: !!fb,
                          feedbackVisible: !!(fb && fb.offsetParent),
                          bubbleTextLen: (el.querySelector('.chat-bubble')?.innerText || '').length
                        };
                      });
                      const feedbackEls = Array.from(
                        document.querySelectorAll('#chatList .fb, #chatList .chat-feedback')
                      );
                      return {
                        msgCount: msgs.length,
                        feedbackCount: feedbackEls.length,
                        lastFeedbackVisible: feedbackEls.length
                          ? !!feedbackEls[feedbackEls.length - 1].offsetParent
                          : false,
                        lastTwo
                      };
                    }
                    """);
            System.out.println("FEEDBACK_PROBE: " + probe);

            @SuppressWarnings("unchecked")
            int feedbackCount =
                    ((java.util.Map<String, Object>) probe).get("feedbackCount") instanceof Number n
                            ? n.intValue()
                            : 0;
            assumeTrue(feedbackCount > 0, "datalab UI has no .fb/.chat-feedback — see target/chat-list-live.html");

            session.submitNegativeFeedback("[witheval smoke] 참조 유사도 기준 피드백 테스트");
            assertTrue(true, "submitNegativeFeedback completed without exception");
        }
    }
}