package kr.visitkorea.witheval.service;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import kr.visitkorea.witheval.service.dto.EvaluationStepResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class EvaluationRunBackgroundService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationRunBackgroundService.class);

    private final EvaluationService evaluationService;
    private final ExecutorService evaluationExecutor;
    private final ConcurrentHashMap<Long, Future<?>> tasks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Boolean> pauseRequested = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Boolean> cancelRequested = new ConcurrentHashMap<>();

    public EvaluationRunBackgroundService(
            EvaluationService evaluationService,
            @Qualifier("evaluationExecutor") ExecutorService evaluationExecutor) {
        this.evaluationService = evaluationService;
        this.evaluationExecutor = evaluationExecutor;
    }

    public void startAutoContinue(Long runId) {
        if (runId == null) {
            return;
        }
        pauseRequested.remove(runId);
        cancelRequested.remove(runId);
        tasks.compute(
                runId,
                (id, existing) -> {
                    if (existing != null && !existing.isDone()) {
                        return existing;
                    }
                    return evaluationExecutor.submit(() -> runLoop(id));
                });
    }

    public void requestPause(Long runId) {
        if (runId != null) {
            pauseRequested.put(runId, true);
        }
    }

    public void requestCancel(Long runId) {
        if (runId == null) {
            return;
        }
        cancelRequested.put(runId, true);
        pauseRequested.put(runId, true);
        Future<?> future = tasks.get(runId);
        if (future != null) {
            future.cancel(true);
        }
    }

    public boolean isCancelRequested(Long runId) {
        return runId != null && cancelRequested.getOrDefault(runId, false);
    }

    public void clearCancelRequested(Long runId) {
        if (runId != null) {
            cancelRequested.remove(runId);
        }
    }

    public boolean isRunning(Long runId) {
        if (runId == null) {
            return false;
        }
        Future<?> future = tasks.get(runId);
        return future != null && !future.isDone();
    }

    /** 백그라운드 루프가 살아 있는 run ID (사이드바·리다이렉트용) */
    public Optional<Long> anyRunningRunId() {
        return tasks.entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isDone())
                .map(java.util.Map.Entry::getKey)
                .findFirst();
    }

    private void runLoop(Long runId) {
        try {
            while (!pauseRequested.getOrDefault(runId, false)
                    && !cancelRequested.getOrDefault(runId, false)) {
                EvaluationStepResult result = evaluationService.processNextStep(runId, null, null);
                if (result.finished() || result.awaitingFeedbackSelection()) {
                    break;
                }
            }
        } catch (Exception ex) {
            log.error("Background evaluation failed for run {}", runId, ex);
        } finally {
            if (cancelRequested.getOrDefault(runId, false)) {
                try {
                    evaluationService.finalizeUserCancellation(runId);
                } catch (Exception ex) {
                    log.error("Failed to persist cancel for run {}", runId, ex);
                }
            }
            tasks.remove(runId);
            pauseRequested.remove(runId);
        }
    }
}