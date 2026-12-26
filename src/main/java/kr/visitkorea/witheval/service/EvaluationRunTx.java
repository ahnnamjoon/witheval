package kr.visitkorea.witheval.service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import kr.visitkorea.witheval.domain.ChatTurn;
import kr.visitkorea.witheval.domain.DatalabChatFeedbackStatus;
import kr.visitkorea.witheval.domain.DimensionScore;
import kr.visitkorea.witheval.domain.EvaluationRun;
import kr.visitkorea.witheval.domain.RunStatus;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.repository.ChatTurnRepository;
import kr.visitkorea.witheval.repository.DimensionScoreRepository;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.service.dto.CollectedAnswer;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 짧은 DB 트랜잭션만 담당합니다. Playwright·OpenAI 호출 전에 커밋해 취소·진행 조회가 막히지 않게 합니다.
 */
@Service
public class EvaluationRunTx {

    private static final EnumSet<RunStatus> CANCEL_TERMINAL_STATUSES =
            EnumSet.of(RunStatus.COMPLETED, RunStatus.PARTIAL, RunStatus.CANCELLED, RunStatus.FAILED);

    private final EvaluationRunRepository runRepository;
    private final ChatTurnRepository chatTurnRepository;
    private final TestCaseRepository testCaseRepository;
    private final DimensionScoreRepository dimensionScoreRepository;

    EvaluationRunTx(
            EvaluationRunRepository runRepository,
            ChatTurnRepository chatTurnRepository,
            TestCaseRepository testCaseRepository,
            DimensionScoreRepository dimensionScoreRepository) {
        this.runRepository = runRepository;
        this.chatTurnRepository = chatTurnRepository;
        this.testCaseRepository = testCaseRepository;
        this.dimensionScoreRepository = dimensionScoreRepository;
    }

    @Transactional
    public long beginCollectionTurn(Long runId, Long testCaseId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        TestCase testCase = testCaseRepository.findById(testCaseId).orElseThrow();
        run.setStatus(RunStatus.COLLECTING);
        runRepository.save(run);
        ChatTurn turn = new ChatTurn();
        turn.setRun(run);
        turn.setTestCase(testCase);
        turn.setQuestion(testCase.getQuestion());
        turn = chatTurnRepository.save(turn);
        return turn.getId();
    }

    @Transactional
    public boolean saveCollectionResult(Long runId, Long turnId, CollectedAnswer collected) {
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        turn.setAnswer(collected.answerText());
        turn.setLatencyMs(collected.latencyMs());
        turn.setAnsweredAt(Instant.now());
        boolean collectionError = false;
        if (collected.rawHint() != null && collected.rawHint().startsWith("playwright-error")) {
            turn.setCollectionError(collected.rawHint());
            collectionError = true;
        }
        chatTurnRepository.save(turn);
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (collectionError) {
            run.setStatus(RunStatus.PARTIAL);
            runRepository.save(run);
        }
        return collectionError;
    }

    @Transactional
    public void markJudging(Long runId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getStatus() == RunStatus.CANCELLED) {
            return;
        }
        run.setStatus(RunStatus.JUDGING);
        runRepository.save(run);
    }

    @Transactional
    public void persistJudgeScores(Long turnId, JudgeResult judge) {
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        dimensionScoreRepository.deleteAllByChatTurnId(turnId);
        for (JudgeResult.DimensionVerdict v : judge.dimensions()) {
            DimensionScore score = new DimensionScore();
            score.setChatTurn(turn);
            score.setDimensionCode(v.code());
            score.setDimensionName(v.name());
            score.setScore(v.score());
            score.setPassed(v.passed());
            score.setRationale(v.rationale());
            dimensionScoreRepository.save(score);
        }
    }

    @Transactional
    public RunStatus updateRunAfterStep(Long runId, int completed, int total, boolean stepCollectionError) {
        return updateRunAfterStep(runId, completed, total, stepCollectionError, false);
    }

    public RunStatus updateRunAfterStep(
            Long runId, int completed, int total, boolean stepCollectionError, boolean deferCompletion) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getStatus() == RunStatus.CANCELLED) {
            return RunStatus.CANCELLED;
        }
        boolean allDone = completed >= total;
        if (allDone && !deferCompletion) {
            RunStatus finalStatus = stepCollectionError || run.getStatus() == RunStatus.PARTIAL
                    ? RunStatus.PARTIAL
                    : RunStatus.COMPLETED;
            if (!stepCollectionError
                    && chatTurnRepository.findByRunIdOrderByIdAsc(runId).stream()
                            .anyMatch(t -> t.getCollectionError() != null)) {
                finalStatus = RunStatus.PARTIAL;
            }
            run.setStatus(finalStatus);
            run.setFinishedAt(Instant.now());
            runRepository.save(run);
            return finalStatus;
        }
        run.setStatus(RunStatus.RUNNING);
        runRepository.save(run);
        return RunStatus.RUNNING;
    }

    @Transactional
    public void finalizeRun(Long runId, RunStatus status) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getStatus() == RunStatus.CANCELLED) {
            if (run.getFinishedAt() == null) {
                run.setFinishedAt(Instant.now());
                runRepository.save(run);
            }
            return;
        }
        run.setStatus(status);
        run.setFinishedAt(Instant.now());
        runRepository.save(run);
    }

    @Transactional
    public void deleteRunCascade(Long runId) {
        if (!runRepository.existsById(runId)) {
            throw new java.util.NoSuchElementException("Run not found: " + runId);
        }
        dimensionScoreRepository.deleteAllByRunId(runId);
        chatTurnRepository.deleteAllByRunId(runId);
        runRepository.deleteById(runId);
    }

    @Transactional
    public void beginAwaitingFeedbackSelection(Long runId, long turnId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        run.setAwaitingFeedbackTurnId(turnId);
        run.setStatus(RunStatus.RUNNING);
        runRepository.save(run);
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        turn.setDatalabFeedbackTarget(null);
        chatTurnRepository.save(turn);
    }

    @Transactional
    public void clearAwaitingFeedback(Long runId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        run.setAwaitingFeedbackTurnId(null);
        runRepository.save(run);
    }

    @Transactional
    public void setTurnFeedbackTarget(long turnId, boolean target) {
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        turn.setDatalabFeedbackTarget(target);
        chatTurnRepository.save(turn);
    }

    @Transactional
    public void saveDatalabChatFeedback(
            long turnId,
            DatalabChatFeedbackStatus status,
            String feedbackText,
            String detail) {
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        turn.setDatalabFeedbackStatus(status);
        turn.setDatalabFeedbackText(feedbackText);
        turn.setDatalabFeedbackDetail(detail);
        if (status == DatalabChatFeedbackStatus.SUBMITTED || status == DatalabChatFeedbackStatus.FAILED) {
            turn.setDatalabFeedbackAt(Instant.now());
        } else {
            turn.setDatalabFeedbackAt(null);
        }
    }

    /** 진행 이력에서 질문 한 건을 제거합니다. 해당 테스트케이스는 이후 단계에서 다시 실행됩니다. */
    @Transactional
    public void deleteTurnFromRun(Long runId, Long turnId) {
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        if (turn.getRun() == null || !turn.getRun().getId().equals(runId)) {
            throw new java.util.NoSuchElementException("Turn not in run: " + turnId);
        }
        dimensionScoreRepository.deleteAllByChatTurnId(turnId);
        chatTurnRepository.delete(turn);

        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getSet() == null) {
            return;
        }
        List<TestCase> allCases =
                testCaseRepository.findBySetIdAndActiveTrueOrderByIdAsc(run.getSet().getId());
        int total = allCases.size();
        Set<Long> doneTestCaseIds = new HashSet<>();
        for (ChatTurn existing : chatTurnRepository.findByRunIdOrderByIdAsc(runId)) {
            if (existing.getTestCase() != null) {
                doneTestCaseIds.add(existing.getTestCase().getId());
            }
        }
        int completed = doneTestCaseIds.size();
        if (completed < total
                && (run.getStatus() == RunStatus.COMPLETED || run.getStatus() == RunStatus.PARTIAL)) {
            run.setStatus(RunStatus.RUNNING);
            run.setFinishedAt(null);
            runRepository.save(run);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markCancelled(Long runId, String errorMessage) {
        if (!runRepository.existsById(runId)) {
            return false;
        }
        String message = errorMessage != null && !errorMessage.isBlank() ? errorMessage : "취소됨";
        int updated = runRepository.markCancelledIfActive(
                runId,
                RunStatus.CANCELLED,
                Instant.now(),
                message,
                CANCEL_TERMINAL_STATUSES);
        return updated > 0
                || runRepository
                        .findById(runId)
                        .map(r -> r.getStatus() == RunStatus.CANCELLED)
                        .orElse(false);
    }
}