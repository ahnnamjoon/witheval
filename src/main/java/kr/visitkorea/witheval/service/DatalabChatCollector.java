package kr.visitkorea.witheval.service;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ConcurrentHashMap;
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

    public CollectedAnswer askForRun(Long runId, String question) {
        return askForRun(runId, question, true);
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