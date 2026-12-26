package kr.visitkorea.witheval.service;

import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.service.dto.CollectedAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class DatalabChatCollector {

    private static final Logger log = LoggerFactory.getLogger(DatalabChatCollector.class);

    private final WithEvalProperties properties;
    private final ConcurrentHashMap<Long, DatalabPlaywrightSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Object> runLocks = new ConcurrentHashMap<>();

    public DatalabChatCollector(WithEvalProperties properties) {
        this.properties = properties;
    }

    public boolean usesPlaywright() {
        return properties.getAuth().isConfigured();
    }

    public boolean isBrowserHeaded() {
        return usesPlaywright() && !properties.getPlaywright().isHeadless();
    }

    public boolean hasActiveBrowser(Long runId) {
        if (runId == null) {
            return false;
        }
        DatalabPlaywrightSession session = sessions.get(runId);
        return session != null && session.isAlive();
    }

    public boolean hasAnyActiveBrowser() {
        return sessions.values().stream().anyMatch(DatalabPlaywrightSession::isAlive);
    }

    public Optional<Long> anyActiveRunId() {
        return sessions.entrySet().stream()
                .filter(e -> e.getValue() != null && e.getValue().isAlive())
                .map(java.util.Map.Entry::getKey)
                .findFirst();
    }

    public CollectedAnswer askForRun(Long runId, String question) {
        return askForRun(runId, question, true);
    }

    /**
     * Judge 대기와 병렬로 피드백 「보내기」 버튼 노출을 폴링합니다.
     *
     * @return 버튼이 보이면 true, 브라우저 없으면 false
     */
    public boolean ensureFeedbackSendButtonReady(Long runId, AtomicBoolean judgingActive) {
        if (!properties.getAuth().isConfigured()) {
            return false;
        }
        Object lock = runLocks.computeIfAbsent(runId, id -> new Object());
        synchronized (lock) {
            DatalabPlaywrightSession session = sessions.get(runId);
            if (session == null || !session.isAlive()) {
                return false;
            }
            try {
                return session.ensureFeedbackSendButtonVisible(judgingActive);
            } catch (Exception ex) {
                log.debug("Feedback send-button wait for run #{}: {}", runId, ex.getMessage());
                return false;
            }
        }
    }

    /**
     * 유사도 미달 시 데이터랩 채팅 UI에 비추천·피드백 텍스트를 제출합니다.
     *
     * @return 전송 성공 여부. 브라우저 없음·미설정이면 {@code null}
     */
    public Boolean submitNegativeFeedback(Long runId, String feedbackText, boolean sendButtonPrimed) {
        return submitChatFeedback(
                runId, DatalabChatFeedbackPolarity.NEGATIVE, feedbackText, sendButtonPrimed);
    }

    public Boolean submitPositiveFeedback(Long runId, String feedbackText, boolean sendButtonPrimed) {
        return submitChatFeedback(
                runId, DatalabChatFeedbackPolarity.POSITIVE, feedbackText, sendButtonPrimed);
    }

    private Boolean submitChatFeedback(
            Long runId,
            DatalabChatFeedbackPolarity polarity,
            String feedbackText,
            boolean sendButtonPrimed) {
        if (!properties.getAuth().isConfigured() || feedbackText == null || feedbackText.isBlank()) {
            return null;
        }
        Object lock = runLocks.computeIfAbsent(runId, id -> new Object());
        synchronized (lock) {
            DatalabPlaywrightSession session = sessions.get(runId);
            if (session == null || !session.isAlive()) {
                log.debug("Skip chat feedback: no active browser for run #{}", runId);
                return null;
            }
            try {
                log.info(
                        "Sending datalab chat {} feedback for run #{}",
                        polarity == DatalabChatFeedbackPolarity.POSITIVE ? "positive" : "negative",
                        runId);
                return session.submitChatFeedback(polarity, feedbackText, sendButtonPrimed);
            } catch (Exception ex) {
                log.warn("Chat feedback failed for run #{}: {}", runId, ex.getMessage(), ex);
                return false;
            }
        }
    }

    private CollectedAnswer askForRun(Long runId, String question, boolean allowSessionRecreate) {
        if (!properties.getAuth().isConfigured()) {
            return mockAnswer(question);
        }
        Object lock = runLocks.computeIfAbsent(runId, id -> new Object());
        synchronized (lock) {
            try {
                DatalabPlaywrightSession session = openSessionIfNeeded(runId);
                return session.ask(question);
            } catch (Exception ex) {
                if (PlaywrightFailureSupport.isBrowserClosed(ex)) {
                    log.warn(
                            "Playwright browser closed for run #{} — discarding session ({})",
                            runId,
                            ex.getMessage());
                    disposeSession(runId);
                    if (allowSessionRecreate) {
                        log.info("Recreating Playwright browser for run #{}", runId);
                        try {
                            return askForRun(runId, question, false);
                        } catch (Exception retryEx) {
                            log.warn("Playwright retry failed for run #{}: {}", runId, retryEx.getMessage());
                            return playwrightError(question, retryEx);
                        }
                    }
                } else {
                    log.warn("Playwright collection failed for run #{}: {}", runId, ex.getMessage());
                }
                return playwrightError(question, ex);
            }
        }
    }

    private DatalabPlaywrightSession openSessionIfNeeded(Long runId) {
        DatalabPlaywrightSession existing = sessions.get(runId);
        if (existing != null && existing.isAlive()) {
            return existing;
        }
        if (existing != null) {
            log.info("Replacing stale Playwright session for run #{}", runId);
            disposeSession(runId);
        }
        return sessions.computeIfAbsent(
                runId,
                id -> {
                    log.info(
                            "Opening Playwright browser for run #{} (headless={})",
                            id,
                            properties.getPlaywright().isHeadless());
                    return DatalabPlaywrightSession.open(properties);
                });
    }

    public void closeRun(Long runId) {
        if (runId == null) {
            return;
        }
        Object lock = runLocks.computeIfAbsent(runId, id -> new Object());
        synchronized (lock) {
            DatalabPlaywrightSession session = sessions.remove(runId);
            if (session != null) {
                log.info("Closing Playwright browser for run #{}", runId);
                safeClose(session);
            }
        }
        runLocks.remove(runId, lock);
    }

    private void disposeSession(Long runId) {
        DatalabPlaywrightSession session = sessions.remove(runId);
        safeClose(session);
    }

    private static void safeClose(DatalabPlaywrightSession session) {
        if (session == null) {
            return;
        }
        try {
            session.close();
        } catch (Exception ex) {
            log.debug("Playwright session close: {}", ex.getMessage());
        }
    }

    private CollectedAnswer playwrightError(String question, Exception ex) {
        CollectedAnswer mock = mockAnswer(question);
        return new CollectedAnswer(
                mock.answerText(),
                mock.latencyMs(),
                "playwright-error: " + PlaywrightFailureSupport.userFacingMessage(ex));
    }

    @PreDestroy
    void shutdown() {
        sessions.keySet().forEach(this::closeRun);
    }

    private CollectedAnswer mockAnswer(String question) {
        long latencyMs = 1200 + (question.length() % 7) * 100L;
        String answer =
                """
                [MOCK] 데이터랩 AI 검색 응답 예시입니다.
                요청: %s
                안내: '지역별 관광현황 > 관광객 수' 메뉴에서 조회기간을 설정한 뒤 엑셀 다운로드를 이용할 수 있습니다.
                (DATALAB 계정이 없어 브라우저를 띄우지 않습니다.)
                """.formatted(question.strip());
        return new CollectedAnswer(answer.strip(), latencyMs, "mock");
    }
}