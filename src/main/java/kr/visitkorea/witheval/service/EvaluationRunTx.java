package kr.visitkorea.witheval.service;

import java.time.Instant;
import java.util.EnumSet;
import kr.visitkorea.witheval.domain.ChatTurn;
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
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getStatus() == RunStatus.CANCELLED) {
            return RunStatus.CANCELLED;
        }
        boolean allDone = completed >= total;
        if (allDone) {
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