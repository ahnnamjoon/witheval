package kr.visitkorea.witheval.service;

import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import kr.visitkorea.witheval.domain.ChatTurn;
import kr.visitkorea.witheval.domain.DatalabChatFeedbackStatus;
import kr.visitkorea.witheval.domain.DimensionScore;
import kr.visitkorea.witheval.domain.EvaluationRun;
import kr.visitkorea.witheval.domain.RunStatus;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseSet;
import kr.visitkorea.witheval.repository.ChatTurnRepository;
import kr.visitkorea.witheval.repository.DimensionScoreRepository;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import kr.visitkorea.witheval.service.dto.CollectedAnswer;
import kr.visitkorea.witheval.service.dto.EvaluationStepResult;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import kr.visitkorea.witheval.service.dto.RunListItem;
import kr.visitkorea.witheval.service.dto.RunProgressView;
import kr.visitkorea.witheval.service.dto.TurnListItem;
import kr.visitkorea.witheval.service.dto.TurnCompareResponse;
import kr.visitkorea.witheval.service.dto.TurnCompareSide;
import kr.visitkorea.witheval.service.dto.TurnDetailNavigation;
import kr.visitkorea.witheval.service.dto.TurnProgressRow;
import kr.visitkorea.witheval.service.dto.TurnScoreSummary;
import kr.visitkorea.witheval.web.LatencyDisplay;
import kr.visitkorea.witheval.web.TestCaseCategoryLabels;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

@Service
public class EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

    private static final EnumSet<RunStatus> IN_PROGRESS_STATUSES =
            EnumSet.of(RunStatus.PENDING, RunStatus.RUNNING, RunStatus.COLLECTING, RunStatus.JUDGING);

    private final TestCaseSetRepository setRepository;
    private final TestCaseRepository testCaseRepository;
    private final EvaluationRunRepository runRepository;
    private final ChatTurnRepository chatTurnRepository;
    private final DimensionScoreRepository dimensionScoreRepository;
    private final DatalabChatCollector collector;
    private final OpenAiJudgeService judgeService;
    private final QuestionIntentFulfillmentService questionIntentFulfillmentService;
    private final EvaluationRunLocker runLocker;
    private final EvaluationRunBackgroundService runBackgroundService;
    private final EvaluationRunTx runTx;

    public EvaluationService(
            TestCaseSetRepository setRepository,
            TestCaseRepository testCaseRepository,
            EvaluationRunRepository runRepository,
            ChatTurnRepository chatTurnRepository,
            DimensionScoreRepository dimensionScoreRepository,
            DatalabChatCollector collector,
            OpenAiJudgeService judgeService,
            QuestionIntentFulfillmentService questionIntentFulfillmentService,
            EvaluationRunLocker runLocker,
            @Lazy EvaluationRunBackgroundService runBackgroundService,
            EvaluationRunTx runTx) {
        this.setRepository = setRepository;
        this.testCaseRepository = testCaseRepository;
        this.runRepository = runRepository;
        this.chatTurnRepository = chatTurnRepository;
        this.dimensionScoreRepository = dimensionScoreRepository;
        this.collector = collector;
        this.judgeService = judgeService;
        this.questionIntentFulfillmentService = questionIntentFulfillmentService;
        this.runLocker = runLocker;
        this.runBackgroundService = runBackgroundService;
        this.runTx = runTx;
    }

    public int countTotalCasesForSet(Long setId) {
        return (int) testCaseRepository.countBySetIdAndActiveTrue(setId);
    }

    public int countTotalCases(Long runId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getSet() == null) {
            return 0;
        }
        return (int) testCaseRepository.countBySetIdAndActiveTrue(run.getSet().getId());
    }

    /** 수집·Judge까지 끝난 턴만 집계 (질문만 열린 빈 턴 제외). */
    public int countCompletedTurns(Long runId) {
        return (int) chatTurnRepository.findByRunIdOrderByIdAsc(runId).stream()
                .filter(this::isTurnFullyProcessed)
                .count();
    }

    private boolean isTurnFullyProcessed(ChatTurn turn) {
        if (turn.getAnsweredAt() == null || turn.getLatencyMs() == null) {
            return false;
        }
        return dimensionScoreRepository.countByChatTurn_Id(turn.getId()) > 0;
    }

    public boolean hasIncompleteTurns(Long runId) {
        return chatTurnRepository.findByRunIdOrderByIdAsc(runId).stream()
                .anyMatch(t -> t.getTestCase() != null && !isTurnFullyProcessed(t));
    }

    public boolean isRunEvaluationComplete(Long runId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (run.getAwaitingFeedbackTurnId() != null) {
            return false;
        }
        int total = countTotalCases(runId);
        if (total <= 0) {
            return false;
        }
        if (hasIncompleteTurns(runId)) {
            return false;
        }
        return countCompletedTurns(runId) >= total
                && run.getFinishedAt() != null
                && (run.getStatus() == RunStatus.COMPLETED || run.getStatus() == RunStatus.PARTIAL);
    }

    public Optional<Long> activeRunIdForSet(Long setId) {
        return runRepository
                .findFirstBySet_IdAndFinishedAtIsNullAndStatusInOrderByStartedAtDesc(setId, IN_PROGRESS_STATUSES)
                .filter(this::isRunInProgress)
                .map(EvaluationRun::getId);
    }

    public Optional<Long> activeRunId() {
        Optional<Long> fromDb = runRepository
                .findFirstByFinishedAtIsNullAndStatusInOrderByStartedAtDesc(IN_PROGRESS_STATUSES)
                .filter(this::isRunInProgress)
                .map(EvaluationRun::getId);
        if (fromDb.isPresent()) {
            return fromDb;
        }
        return workerActiveRunId();
    }

    /** 백그라운드 스레드 또는 Playwright 세션이 살아 있는 run (실제 실행 중). */
    public Optional<Long> workerActiveRunId() {
        Optional<Long> bg = runBackgroundService.anyRunningRunId();
        if (bg.isPresent()) {
            return bg;
        }
        return collector.anyActiveRunId();
    }

    public boolean isWorkerActive(Long runId) {
        if (runId == null) {
            return false;
        }
        return runBackgroundService.isRunning(runId) || collector.hasActiveBrowser(runId);
    }

    private boolean isRunAborted(Long runId) {
        if (runId == null) {
            return false;
        }
        if (runBackgroundService.isCancelRequested(runId)) {
            return true;
        }
        return runRepository.findById(runId).map(r -> r.getStatus() == RunStatus.CANCELLED).orElse(false);
    }

    private EvaluationStepResult finishAbortedStep(Long runId, int completed, int total) {
        runTx.markCancelled(runId, "사용자가 실행을 취소했습니다.");
        collector.closeRun(runId);
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        return finishedResult(run, completed, total, "실행이 취소되었습니다.");
    }

    private boolean isRunInProgress(EvaluationRun run) {
        if (run.getFinishedAt() != null) {
            return false;
        }
        if (run.getStatus() == RunStatus.COMPLETED
                || run.getStatus() == RunStatus.PARTIAL
                || run.getStatus() == RunStatus.CANCELLED) {
            return false;
        }
        int total = countTotalCases(run.getId());
        int completed = countCompletedTurns(run.getId());
        if (total > 0 && completed >= total) {
            return false;
        }
        return IN_PROGRESS_STATUSES.contains(run.getStatus());
    }

    public RunProgressView runProgress(Long runId, boolean backgroundActive) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        int total = countTotalCases(runId);
        int completed = countCompletedTurns(runId);
        boolean awaitingFeedback = run.getAwaitingFeedbackTurnId() != null;
        boolean finished =
                !awaitingFeedback
                        && (run.getStatus() == RunStatus.COMPLETED
                                || run.getStatus() == RunStatus.PARTIAL
                                || run.getStatus() == RunStatus.CANCELLED
                                || (total > 0 && completed >= total));
        boolean browserOpen = collector.hasActiveBrowser(runId);
        boolean workerActive = backgroundActive || browserOpen;
        String message;
        if (run.getStatus() == RunStatus.CANCELLED) {
            message = "실행이 취소되었습니다. 완료된 질문 이력은 유지됩니다.";
        } else if (finished) {
            message = "평가가 완료되었습니다.";
        } else if (runBackgroundService.isCancelRequested(runId)) {
            message = "취소 처리 중입니다. 잠시 후 상태가 갱신됩니다.";
        } else if (run.getAwaitingFeedbackTurnId() != null) {
            message =
                    "답변을 확인한 뒤 피드백 대상 여부를 선택하고 「확정 후 계속」을 눌러 주세요. (브라우저는 해당 답변 화면을 유지합니다)";
        } else if (workerActive) {
            message = "평가가 진행 중입니다.";
        } else if (run.getStatus() == RunStatus.COLLECTING || run.getStatus() == RunStatus.JUDGING) {
            message = "이전 단계가 중단된 상태입니다. 서버 재기동 후라면 「이어서 실행」을 누르세요.";
        } else if (completed > 0) {
            message = "대기 중입니다. 「이어서 실행」으로 다음 질문을 진행하세요.";
        } else {
            message = "대기 중입니다. 「질문 실행」으로 시작하세요.";
        }
        List<TurnProgressRow> turns = new ArrayList<>();
        int index = 1;
        Long awaitingTurnId = run.getAwaitingFeedbackTurnId();
        for (TurnListItem item : turnListItemsForRun(runId)) {
            ChatTurn turn = item.turn();
            turns.add(new TurnProgressRow(
                    index++,
                    turn.getId(),
                    TestCaseCategoryLabels.labelForTurn(turn.getTestCase()),
                    turn.getQuestion(),
                    LatencyDisplay.seconds(turn.getLatencyMs()),
                    turn.getCollectionError() != null,
                    item.scores().overallScore(),
                    item.scores().referenceSimilarity(),
                    item.scores().referenceSimilarityPass(),
                    turn.getDatalabFeedbackTarget(),
                    awaitingTurnId != null && awaitingTurnId.equals(turn.getId())));
        }
        return new RunProgressView(
                runId,
                run.getStatus(),
                completed,
                total,
                finished,
                backgroundActive,
                browserOpen,
                workerActive,
                message,
                turns,
                run.isDatalabChatFeedbackEnabled(),
                awaitingTurnId != null,
                awaitingTurnId);
    }

    public EvaluationStepResult processNextStep(Long runId, Long setId, String title) {
        return processNextStep(runId, setId, title, null);
    }

    public EvaluationStepResult processNextStep(
            Long runId, Long setId, String title, Boolean datalabChatFeedbackEnabled) {
        EvaluationRun run;
        if (runId == null) {
            if (setId == null) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "runId 또는 setId가 필요합니다.");
            }
            List<TestCase> preview =
                    testCaseRepository.findBySetIdAndActiveTrueOrderByIdAsc(setId);
            if (preview.isEmpty()) {
                return stepResult(
                        true,
                        RunStatus.FAILED,
                        0,
                        0,
                        null,
                        "NO_CASES",
                        null,
                        false,
                        null,
                        "실행할 질문이 없습니다. 질문 세트에 테스트케이스를 추가하세요.");
            }
            run = resumeOrCreateRun(setId, title, preview.size(), datalabChatFeedbackEnabled);
            runId = run.getId();
        } else {
            var found = runRepository.findById(runId);
            if (found.isEmpty()) {
                if (setId == null) {
                    throw new org.springframework.web.server.ResponseStatusException(
                            org.springframework.http.HttpStatus.NOT_FOUND,
                            "평가 Run을 찾을 수 없습니다. 목록에서 다시 실행하세요.");
                }
                List<TestCase> preview =
                        testCaseRepository.findBySetIdAndActiveTrueOrderByIdAsc(setId);
                if (preview.isEmpty()) {
                    return stepResult(
                            true,
                            RunStatus.FAILED,
                            0,
                            0,
                            null,
                            "NO_CASES",
                            null,
                            false,
                            null,
                            "실행할 질문이 없습니다. 질문 세트에 테스트케이스를 추가하세요.");
                }
                run = resumeOrCreateRun(setId, title, preview.size(), datalabChatFeedbackEnabled);
                runId = run.getId();
            } else {
                run = found.get();
            }
        }

        Long lockRunId = runId;
        try {
            PlannedStep planned = runLocker.withRunLock(lockRunId, () -> planStep(lockRunId));
            if (planned.terminal != null) {
                return planned.terminal;
            }
            return executeStepWork(planned.work);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("평가 단계 실행 실패", ex);
        }
    }

    private record StepWork(long turnId, TestCase testCase, int completedBefore, int total, Long runId) {}

    private static final class PlannedStep {
        final EvaluationStepResult terminal;
        final StepWork work;

        private PlannedStep(EvaluationStepResult terminal, StepWork work) {
            this.terminal = terminal;
            this.work = work;
        }

        static PlannedStep terminal(EvaluationStepResult result) {
            return new PlannedStep(result, null);
        }

        static PlannedStep ready(StepWork work) {
            return new PlannedStep(null, work);
        }
    }

    private PlannedStep planStep(Long runId) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();

        if (run.getAwaitingFeedbackTurnId() != null) {
            return PlannedStep.terminal(awaitingFeedbackHoldResult(run));
        }

        if (run.getStatus() == RunStatus.CANCELLED) {
            return PlannedStep.terminal(
                    finishedResult(
                            run,
                            countCompletedTurns(runId),
                            countTotalCases(runId),
                            "취소된 평가입니다. 이력은 유지됩니다."));
        }
        if (runBackgroundService.isCancelRequested(runId)
                || runRepository.findById(runId).map(r -> r.getStatus() == RunStatus.CANCELLED).orElse(false)) {
            return PlannedStep.terminal(
                    finishRun(
                            runId,
                            RunStatus.CANCELLED,
                            countCompletedTurns(runId),
                            countTotalCases(runId),
                            "실행이 취소되었습니다."));
        }
        if (hasIncompleteTurns(runId)) {
            if (run.getFinishedAt() != null) {
                run.setFinishedAt(null);
                run.setStatus(RunStatus.RUNNING);
                runRepository.save(run);
            }
        } else if (run.getStatus() == RunStatus.COMPLETED || run.getStatus() == RunStatus.PARTIAL) {
            return PlannedStep.terminal(
                    finishedResult(run, countCompletedTurns(runId), countTotalCases(runId), "이미 완료된 평가입니다."));
        }
        if (run.getSet() == null) {
            return PlannedStep.terminal(finishRun(runId, RunStatus.FAILED, 0, 0, "질문 세트가 없습니다."));
        }

        List<TestCase> allCases =
                testCaseRepository.findBySetIdAndActiveTrueOrderByIdAsc(run.getSet().getId());
        int total = allCases.size();
        Set<Long> doneTestCaseIds = new HashSet<>();
        for (ChatTurn existing : chatTurnRepository.findByRunIdOrderByIdAsc(runId)) {
            if (existing.getTestCase() != null && isTurnFullyProcessed(existing)) {
                doneTestCaseIds.add(existing.getTestCase().getId());
            }
        }
        int completed = doneTestCaseIds.size();

        for (ChatTurn incomplete : chatTurnRepository.findByRunIdOrderByIdAsc(runId)) {
            if (incomplete.getTestCase() != null && !isTurnFullyProcessed(incomplete)) {
                return PlannedStep.ready(
                        new StepWork(incomplete.getId(), incomplete.getTestCase(), completed, total, runId));
            }
        }

        TestCase next = allCases.stream()
                .filter(tc -> !doneTestCaseIds.contains(tc.getId()))
                .findFirst()
                .orElse(null);

        if (next == null) {
            RunStatus finalStatus = run.getStatus() == RunStatus.PARTIAL ? RunStatus.PARTIAL : RunStatus.COMPLETED;
            boolean anyError = chatTurnRepository.findByRunIdOrderByIdAsc(runId).stream()
                    .anyMatch(t -> t.getCollectionError() != null);
            if (anyError && finalStatus != RunStatus.PARTIAL) {
                finalStatus = RunStatus.PARTIAL;
            }
            return PlannedStep.terminal(
                    finishRun(runId, finalStatus, completed, total, "모든 질문 처리가 완료되었습니다."));
        }

        long turnId = runTx.beginCollectionTurn(runId, next.getId());
        return PlannedStep.ready(new StepWork(turnId, next, completed, total, runId));
    }

    /** Playwright·OpenAI 구간은 run 락 밖에서 실행합니다. */
    private EvaluationStepResult executeStepWork(StepWork work) {
        Long runId = work.runId();
        TestCase testCase = work.testCase();
        int completedBefore = work.completedBefore();
        int total = work.total();
        long turnId = work.turnId();

        CollectedAnswer collected = collector.askForRun(runId, testCase.getQuestion());

        if (isRunAborted(runId)) {
            runTx.saveCollectionResult(runId, turnId, collected);
            return finishAbortedStep(runId, completedBefore + 1, total);
        }

        boolean collectionError = runTx.saveCollectionResult(runId, turnId, collected);
        if (isRunAborted(runId)) {
            return finishAbortedStep(runId, completedBefore + 1, total);
        }
        runTx.markJudging(runId);

        boolean chatFeedbackEnabled =
                runRepository.findById(runId).map(EvaluationRun::isDatalabChatFeedbackEnabled).orElse(true);

        CompletableFuture<JudgeResult> judgeFuture = CompletableFuture.supplyAsync(
                () -> judgeService.judge(
                        testCase,
                        testCase.getQuestion(),
                        collected.answerText(),
                        collected.latencyMs()));
        JudgeResult judge = judgeFuture.join();
        judge = judgeService.supplementReferenceSimilarity(
                testCase, testCase.getQuestion(), collected.answerText(), judge);
        JudgeResult.DimensionVerdict intentVerdict = questionIntentFulfillmentService.deriveFromJudge(
                judge, testCase, testCase.getQuestion(), collected.answerText());
        judge = judgeService.withDimension(judge, intentVerdict);

        Integer overallScore = judge.overallScore();
        Integer referenceSimilarity = referenceSimilarityScore(judge);
        if (referenceSimilarity == null) {
            log.warn(
                    "REFERENCE_SIMILARITY still missing for run #{} turn #{} — 피드백 스킵 가능",
                    runId,
                    turnId);
        }
        Boolean referenceSimilarityPass = referenceSimilarityPass(judge);
        runTx.persistJudgeScores(turnId, judge);

        if (!chatFeedbackEnabled) {
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.SKIPPED,
                    null,
                    "이 Run은 답변 피드백 자동 제출이 꺼져 있습니다.");
        }

        int completed = completedBefore + 1;
        if (isRunAborted(runId)) {
            return finishAbortedStep(runId, completed, total);
        }
        boolean allDone = completed >= total;
        RunStatus afterStatus =
                runTx.updateRunAfterStep(runId, completed, total, collectionError, chatFeedbackEnabled);

        if (chatFeedbackEnabled) {
            runTx.beginAwaitingFeedbackSelection(runId, turnId);
            String awaitMsg =
                    allDone
                            ? "마지막 질문입니다. 답변을 확인한 뒤 피드백 대상을 선택해 주세요."
                            : "답변을 확인한 뒤 피드백 대상을 선택해 주세요.";
            return stepResult(
                    false,
                    afterStatus,
                    completed,
                    total,
                    testCase.getQuestion(),
                    "AWAIT_FEEDBACK",
                    turnId,
                    collectionError,
                    runId,
                    awaitMsg,
                    overallScore,
                    referenceSimilarity,
                    referenceSimilarityPass,
                    true,
                    turnId);
        }

        if (allDone) {
            collector.closeRun(runId);
            return stepResult(
                    true,
                    afterStatus,
                    completed,
                    total,
                    testCase.getQuestion(),
                    "DONE",
                    turnId,
                    collectionError,
                    runId,
                    browserDoneMessage(),
                    overallScore,
                    referenceSimilarity,
                    referenceSimilarityPass);
        }

        return stepResult(
                false,
                afterStatus,
                completed,
                total,
                testCase.getQuestion(),
                "STEP_DONE",
                turnId,
                collectionError,
                runId,
                stepProgressMessage(completed, total),
                overallScore,
                referenceSimilarity,
                referenceSimilarityPass,
                false,
                null);
    }

    public RunProgressView confirmFeedbackDecision(Long runId, Long turnId, boolean target) {
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        if (!run.isDatalabChatFeedbackEnabled()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "이 Run은 답변 피드백이 꺼져 있습니다.");
        }
        if (run.getAwaitingFeedbackTurnId() == null || !run.getAwaitingFeedbackTurnId().equals(turnId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "피드백 대상 선택 대기 중인 턴이 아닙니다.");
        }
        ChatTurn turn = chatTurnRepository.findById(turnId).orElseThrow();
        TestCase testCase = turn.getTestCase();
        runTx.setTurnFeedbackTarget(turnId, target);
        if (target) {
            JudgeResult judge = judgeResultFromStoredScores(turnId);
            Integer referenceSimilarity = referenceSimilarityScore(judge);
            AtomicBoolean judgingInactive = new AtomicBoolean(false);
            boolean sendReady = collector.ensureFeedbackSendButtonReady(runId, judgingInactive);
            submitChatFeedbackBySimilarity(
                    runId, turnId, testCase, judge, referenceSimilarity, sendReady);
        } else {
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.SKIPPED,
                    null,
                    "사용자가 피드백 대상에서 제외함");
        }
        runTx.clearAwaitingFeedback(runId);
        int completed = countCompletedTurns(runId);
        int total = countTotalCases(runId);
        if (completed >= total) {
            boolean anyError = chatTurnRepository.findByRunIdOrderByIdAsc(runId).stream()
                    .anyMatch(t -> t.getCollectionError() != null);
            RunStatus finalStatus = anyError ? RunStatus.PARTIAL : RunStatus.COMPLETED;
            runTx.finalizeRun(runId, finalStatus);
            collector.closeRun(runId);
        } else {
            runBackgroundService.startAutoContinue(runId);
        }
        return runProgress(runId, runBackgroundService.isRunning(runId));
    }

    private JudgeResult judgeResultFromStoredScores(long turnId) {
        var stored = dimensionScoreRepository.findByChatTurnIdOrderByIdAsc(turnId);
        var dims = stored.stream()
                .map(s -> new JudgeResult.DimensionVerdict(
                        s.getDimensionCode(),
                        s.getDimensionName(),
                        s.getScore(),
                        s.getPassed(),
                        s.getRationale()))
                .toList();
        var avg =
                dims.stream()
                        .map(JudgeResult.DimensionVerdict::score)
                        .filter(s -> s != null)
                        .mapToInt(Integer::intValue)
                        .average();
        Integer overall = avg.isPresent() ? (int) Math.round(avg.getAsDouble()) : null;
        boolean pass = dims.stream().allMatch(d -> Boolean.TRUE.equals(d.passed()));
        return new JudgeResult(dims, overall, pass, null);
    }

    private EvaluationStepResult awaitingFeedbackHoldResult(EvaluationRun run) {
        int completed = countCompletedTurns(run.getId());
        int total = countTotalCases(run.getId());
        return stepResult(
                false,
                run.getStatus(),
                completed,
                total,
                null,
                "AWAIT_FEEDBACK",
                run.getAwaitingFeedbackTurnId(),
                false,
                run.getId(),
                "답변을 확인한 뒤 피드백 대상을 선택해 주세요.",
                null,
                null,
                null,
                true,
                run.getAwaitingFeedbackTurnId());
    }

    private EvaluationStepResult finishRun(
            Long runId, RunStatus status, int completed, int total, String message) {
        runTx.finalizeRun(runId, status);
        collector.closeRun(runId);
        EvaluationRun run = runRepository.findById(runId).orElseThrow();
        return finishedResult(run, completed, total, message);
    }

    private EvaluationStepResult finishedResult(EvaluationRun run, int completed, int total, String message) {
        return stepResult(true, run.getStatus(), completed, total, null, "DONE", null, false, run.getId(), message);
    }

    private EvaluationStepResult stepResult(
            boolean finished,
            RunStatus runStatus,
            int completed,
            int total,
            String currentQuestion,
            String phase,
            Long turnId,
            boolean collectionError,
            Long runId,
            String message) {
        return stepResult(
                finished,
                runStatus,
                completed,
                total,
                currentQuestion,
                phase,
                turnId,
                collectionError,
                runId,
                message,
                null,
                null,
                null);
    }

    private EvaluationStepResult stepResult(
            boolean finished,
            RunStatus runStatus,
            int completed,
            int total,
            String currentQuestion,
            String phase,
            Long turnId,
            boolean collectionError,
            Long runId,
            String message,
            Integer overallScore,
            Integer referenceSimilarity,
            Boolean referenceSimilarityPass) {
        return stepResult(
                finished,
                runStatus,
                completed,
                total,
                currentQuestion,
                phase,
                turnId,
                collectionError,
                runId,
                message,
                overallScore,
                referenceSimilarity,
                referenceSimilarityPass,
                false,
                null);
    }

    private EvaluationStepResult stepResult(
            boolean finished,
            RunStatus runStatus,
            int completed,
            int total,
            String currentQuestion,
            String phase,
            Long turnId,
            boolean collectionError,
            Long runId,
            String message,
            Integer overallScore,
            Integer referenceSimilarity,
            Boolean referenceSimilarityPass,
            boolean awaitingFeedbackSelection,
            Long awaitingFeedbackTurnId) {
        boolean automation = collector.usesPlaywright();
        boolean headed = collector.isBrowserHeaded();
        boolean sessionOpen = collector.hasActiveBrowser(runId);
        return new EvaluationStepResult(
                finished,
                runStatus,
                completed,
                total,
                currentQuestion,
                phase,
                turnId,
                collectionError,
                automation,
                headed,
                sessionOpen,
                runId,
                message,
                overallScore,
                referenceSimilarity,
                referenceSimilarityPass,
                awaitingFeedbackSelection,
                awaitingFeedbackTurnId);
    }

    private static Integer referenceSimilarityScore(JudgeResult judge) {
        return judge.dimensions().stream()
                .filter(d -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(d.code()))
                .map(JudgeResult.DimensionVerdict::score)
                .findFirst()
                .orElse(null);
    }

    private static Boolean referenceSimilarityPass(JudgeResult judge) {
        return judge.dimensions().stream()
                .filter(d -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(d.code()))
                .map(JudgeResult.DimensionVerdict::passed)
                .findFirst()
                .orElse(null);
    }

    /** 참조 유사도가 이 값 **미만**이면 👎·안내 문구 제출 */
    private static final int CHAT_FEEDBACK_NEGATIVE_SIMILARITY_BELOW = 60;
    private static final int CHAT_FEEDBACK_POSITIVE_SIMILARITY_MIN = 80;

    private void submitChatFeedbackBySimilarity(
            Long runId,
            long turnId,
            TestCase testCase,
            JudgeResult judge,
            Integer referenceSimilarity,
            boolean feedbackSendButtonReady) {
        QuestionIntentKind questionIntent =
                QuestionIntentResolver.resolve(testCase, testCase != null ? testCase.getQuestion() : null);

        if (referenceSimilarity == null) {
            log.debug("Skip chat feedback for run #{}: reference similarity score missing", runId);
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.SKIPPED,
                    null,
                    "참조 유사도 점수 없음 — 피드백 미시도");
            return;
        }
        boolean similarityHigh = referenceSimilarity >= CHAT_FEEDBACK_POSITIVE_SIMILARITY_MIN;
        boolean similarityBelowThreshold = referenceSimilarity < CHAT_FEEDBACK_NEGATIVE_SIMILARITY_BELOW;

        DatalabChatFeedbackPolarity polarity;
        String feedback;
        String submitDetailSubmitted;
        if (similarityHigh) {
            polarity = DatalabChatFeedbackPolarity.POSITIVE;
            feedback = DatalabChatFeedbackComposer.forHighSimilarity();
            submitDetailSubmitted =
                    "데이터랩 AI 검색 채팅에 👍 선택 후 아래 문구를 보냈습니다. "
                            + similarityAuditLine(referenceSimilarity);
            log.info(
                    "Chat positive feedback for run #{} turn #{} (reference similarity {} >= {})",
                    runId,
                    turnId,
                    referenceSimilarity,
                    CHAT_FEEDBACK_POSITIVE_SIMILARITY_MIN);
        } else if (similarityBelowThreshold) {
            Optional<JudgeResult.DimensionVerdict> verdictOpt = referenceSimilarityVerdict(judge);
            polarity = DatalabChatFeedbackPolarity.NEGATIVE;
            feedback = DatalabChatFeedbackComposer.forLowSimilarity(
                    testCase, questionIntent, verdictOpt.orElse(null));
            submitDetailSubmitted =
                    "데이터랩 AI 검색 채팅에 👎 선택 후 아래 문구를 보냈습니다. "
                            + similarityAuditLine(referenceSimilarity);
            log.info(
                    "Chat negative feedback for run #{} turn #{} (reference similarity {} < {})",
                    runId,
                    turnId,
                    referenceSimilarity,
                    CHAT_FEEDBACK_NEGATIVE_SIMILARITY_BELOW);
        } else {
            log.debug(
                    "Skip chat feedback for run #{}: reference similarity {} (피드백 구간 아님)",
                    runId,
                    referenceSimilarity);
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.NOT_REQUIRED,
                    null,
                    "참조 유사도 "
                            + referenceSimilarity
                            + "% ("
                            + CHAT_FEEDBACK_NEGATIVE_SIMILARITY_BELOW
                            + "% 이상 "
                            + CHAT_FEEDBACK_POSITIVE_SIMILARITY_MIN
                            + "% 미만 — 피드백 미제출)");
            return;
        }
        if (!collector.usesPlaywright()) {
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.SKIPPED,
                    feedback,
                    "DATALAB 계정 미설정 — MOCK 수집만 수행, 채팅 피드백 미전송");
            return;
        }
        Boolean submitted = polarity == DatalabChatFeedbackPolarity.POSITIVE
                ? collector.submitPositiveFeedback(runId, feedback, feedbackSendButtonReady)
                : collector.submitNegativeFeedback(runId, feedback, feedbackSendButtonReady);
        if (submitted == null) {
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.SKIPPED,
                    feedback,
                    "활성 브라우저 세션 없음 — 피드백 미전송");
        } else if (submitted) {
            runTx.saveDatalabChatFeedback(
                    turnId, DatalabChatFeedbackStatus.SUBMITTED, feedback, submitDetailSubmitted);
        } else {
            runTx.saveDatalabChatFeedback(
                    turnId,
                    DatalabChatFeedbackStatus.FAILED,
                    feedback,
                    "전송 시도했으나 UI·API에서 완료를 확인하지 못했습니다.");
        }
    }

    private static String similarityAuditLine(Integer referenceSimilarity) {
        if (referenceSimilarity == null) {
            return "참조 유사도 없음";
        }
        return "참조 유사도 " + referenceSimilarity + "%";
    }

    private static Optional<JudgeResult.DimensionVerdict> referenceSimilarityVerdict(JudgeResult judge) {
        return judge.dimensions().stream()
                .filter(d -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(d.code()))
                .findFirst();
    }

    private EvaluationRun resumeOrCreateRun(Long setId, String title, int totalCases, Boolean datalabChatFeedback) {
        var existing = runRepository.findFirstBySet_IdAndFinishedAtIsNullAndStatusInOrderByStartedAtDesc(
                setId, IN_PROGRESS_STATUSES);
        if (existing.isPresent()) {
            EvaluationRun run = existing.get();
            if (countCompletedTurns(run.getId()) < totalCases) {
                return run;
            }
        }
        return persistNewRun(setId, title, datalabChatFeedback);
    }

    private EvaluationRun persistNewRun(Long setId, String title, Boolean datalabChatFeedback) {
        TestCaseSet set = setRepository.findById(setId).orElseThrow();
        EvaluationRun run = new EvaluationRun();
        run.setSet(set);
        run.setTitle(title != null && !title.isBlank() ? title : set.getName() + " 평가");
        run.setStatus(RunStatus.RUNNING);
        run.setDatalabChatFeedbackEnabled(datalabChatFeedback == null || datalabChatFeedback);
        return runRepository.save(run);
    }

    public List<EvaluationRun> runsWithHistory() {
        return runRepository.findRecentWithTurns(org.springframework.data.domain.PageRequest.of(0, 50));
    }

    public List<RunListItem> runListItemsWithHistory() {
        return runsWithHistory().stream().map(this::toRunListItem).toList();
    }

    private RunListItem toRunListItem(EvaluationRun run) {
        int completed = countCompletedTurns(run.getId());
        int total = countTotalCases(run.getId());
        boolean inProgress = isRunInProgress(run);
        boolean backgroundActive = runBackgroundService.isRunning(run.getId());
        boolean workerActive = isWorkerActive(run.getId());
        return new RunListItem(
                run,
                completed,
                total,
                averageScoresForRun(run.getId()),
                inProgress,
                backgroundActive,
                workerActive);
    }

    private String stepProgressMessage(int completed, int total) {
        if (collector.isBrowserHeaded()) {
            return "질문 " + completed + "/" + total + " 완료 · 다음 질문을 준비할 수 있습니다";
        }
        return "질문 " + completed + "/" + total + " 처리 완료";
    }

    private String browserDoneMessage() {
        if (collector.isBrowserHeaded()) {
            return "평가가 완료되었습니다.";
        }
        return "평가가 완료되었습니다.";
    }

    public List<ChatTurn> turnsForRun(Long runId) {
        return chatTurnRepository.findByRunIdWithTestCaseOrderByIdAsc(runId);
    }

    public List<TurnListItem> turnListItemsForRun(Long runId) {
        List<ChatTurn> turns = turnsForRun(runId);
        Map<Long, TurnScoreSummary> summaries = summarizeTurnScores(turns);
        return turns.stream()
                .map(t -> new TurnListItem(t, summaries.getOrDefault(t.getId(), TurnScoreSummary.empty())))
                .toList();
    }

    public TurnDetailNavigation turnDetailNavigation(Long turnId) {
        ChatTurn turn =
                chatTurnRepository.findById(turnId).orElseThrow();
        List<ChatTurn> ordered;
        String scopeLabel;
        if (turn.getRun() != null) {
            ordered = chatTurnRepository.findByRunIdOrderByIdAsc(turn.getRun().getId());
            scopeLabel = "Run #" + turn.getRun().getId();
        } else {
            ordered = recentTurns();
            scopeLabel = "최근 질의응답";
        }
        if (ordered.isEmpty()) {
            return TurnDetailNavigation.none();
        }
        int index = -1;
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId().equals(turnId)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            return TurnDetailNavigation.none();
        }
        Optional<Long> prev = index > 0 ? Optional.of(ordered.get(index - 1).getId()) : Optional.empty();
        Optional<Long> next =
                index < ordered.size() - 1 ? Optional.of(ordered.get(index + 1).getId()) : Optional.empty();
        return new TurnDetailNavigation(prev, next, index + 1, ordered.size(), scopeLabel);
    }

    @Transactional
    public TurnCompareResponse compareTurns(Long turnIdA, Long turnIdB) {
        if (turnIdA.equals(turnIdB)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "서로 다른 두 질문을 선택하세요.");
        }
        ChatTurn turnA = chatTurnRepository
                .findByIdWithTestCaseAndRun(turnIdA)
                .orElseThrow();
        ChatTurn turnB = chatTurnRepository
                .findByIdWithTestCaseAndRun(turnIdB)
                .orElseThrow();
        Map<Long, TurnScoreSummary> summaries =
                summarizeTurnScores(List.of(turnA, turnB));
        int indexA = indexInRun(turnA);
        int indexB = indexInRun(turnB);
        TurnCompareSide left = toCompareSide(turnA, indexA, summaries.get(turnA.getId()));
        TurnCompareSide right = toCompareSide(turnB, indexB, summaries.get(turnB.getId()));
        boolean sameRun = turnA.getRun().getId().equals(turnB.getRun().getId());
        return new TurnCompareResponse(
                sameRun, turnA.getRun().getId(), turnB.getRun().getId(), left, right);
    }

    private int indexInRun(ChatTurn turn) {
        List<ChatTurn> ordered = chatTurnRepository.findByRunIdOrderByIdAsc(turn.getRun().getId());
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getId().equals(turn.getId())) {
                return i + 1;
            }
        }
        return 0;
    }

    private static TurnCompareSide toCompareSide(ChatTurn turn, int index, TurnScoreSummary scores) {
        TestCase tc = turn.getTestCase();
        TurnScoreSummary s = scores != null ? scores : TurnScoreSummary.empty();
        String menuPath = null;
        String reference = null;
        String region = null;
        String period = null;
        String metric = null;
        if (tc != null) {
            region = tc.getExpectedRegion();
            period = tc.getExpectedPeriod();
            metric = tc.getExpectedMetric();
            reference = tc.getReferenceAnswer();
            menuPath = joinPath(tc.getDatalabMenu(), tc.getDatalabTab(), tc.getDatalabCard());
        }
        return new TurnCompareSide(
                index,
                turn.getId(),
                turn.getRun().getId(),
                TestCaseCategoryLabels.labelForTurn(tc),
                region,
                period,
                metric,
                menuPath,
                turn.getQuestion(),
                reference,
                turn.getAnswer(),
                turn.getCollectionError(),
                s.overallScore(),
                s.referenceSimilarity(),
                s.referenceSimilarityPass());
    }

    private static String joinPath(String menu, String tab, String card) {
        String m = menu != null ? menu : "-";
        String t = tab != null ? tab : "-";
        String c = card != null ? card : "-";
        return m + " > " + t + " > " + c;
    }

    public TurnScoreSummary averageScoresForRun(Long runId) {
        List<TurnListItem> items = turnListItemsForRun(runId);
        if (items.isEmpty()) {
            return TurnScoreSummary.empty();
        }
        double overall = items.stream()
                .map(TurnListItem::scores)
                .map(TurnScoreSummary::overallScore)
                .filter(s -> s != null)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(Double.NaN);
        double similarity = items.stream()
                .map(TurnListItem::scores)
                .map(TurnScoreSummary::referenceSimilarity)
                .filter(s -> s != null)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(Double.NaN);
        Integer overallScore = Double.isNaN(overall) ? null : (int) Math.round(overall);
        Integer simScore = Double.isNaN(similarity) ? null : (int) Math.round(similarity);
        return new TurnScoreSummary(overallScore, simScore, null);
    }

    public List<TurnListItem> recentTurnListItems() {
        List<ChatTurn> turns = recentTurns();
        Map<Long, TurnScoreSummary> summaries = summarizeTurnScores(turns);
        return turns.stream()
                .map(t -> new TurnListItem(t, summaries.getOrDefault(t.getId(), TurnScoreSummary.empty())))
                .toList();
    }

    public Map<Long, TurnScoreSummary> summarizeTurnScores(List<ChatTurn> turns) {
        if (turns.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = turns.stream().map(ChatTurn::getId).toList();
        List<DimensionScore> scores = dimensionScoreRepository.findByChatTurn_IdIn(ids);
        Map<Long, List<DimensionScore>> byTurn =
                scores.stream().collect(Collectors.groupingBy(s -> s.getChatTurn().getId()));
        Map<Long, TurnScoreSummary> result = new HashMap<>();
        for (Long turnId : ids) {
            result.put(turnId, buildTurnScoreSummary(byTurn.get(turnId)));
        }
        return result;
    }

    private static TurnScoreSummary buildTurnScoreSummary(List<DimensionScore> scores) {
        if (scores == null || scores.isEmpty()) {
            return TurnScoreSummary.empty();
        }
        int overall = (int) scores.stream()
                .map(DimensionScore::getScore)
                .filter(s -> s != null)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0);
        DimensionScore similarity = scores.stream()
                .filter(s -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(s.getDimensionCode()))
                .filter(s -> s.getScore() != null)
                .reduce((a, b) -> b)
                .orElse(null);
        Integer simScore = similarity != null ? similarity.getScore() : null;
        Boolean simPass = similarity != null ? similarity.getPassed() : null;
        return new TurnScoreSummary(overall, simScore, simPass);
    }

    /** HTTP 취소·백그라운드 루프 종료 시 공통으로 DB 상태를 맞춥니다. */
    public void finalizeUserCancellation(Long runId) {
        if (runId == null) {
            return;
        }
        try {
            collector.closeRun(runId);
        } catch (Exception ex) {
            log.warn("closeRun on cancel runId={}: {}", runId, ex.getMessage());
        }
        markCancelledResilient(runId);
        if (runRepository.findById(runId).map(r -> r.getStatus() == RunStatus.CANCELLED).orElse(false)) {
            runBackgroundService.clearCancelRequested(runId);
        }
    }

    public RunProgressView cancelRun(Long runId) {
        runBackgroundService.requestCancel(runId);
        finalizeUserCancellation(runId);
        try {
            return runProgress(runId, runBackgroundService.isRunning(runId));
        } catch (Exception ex) {
            log.error("runProgress after cancel failed runId={}", runId, ex);
            return cancelledProgressFallback(runId);
        }
    }

    private void markCancelledResilient(Long runId) {
        String msg = "사용자가 실행을 취소했습니다.";
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                if (runTx.markCancelled(runId, msg)) {
                    return;
                }
                return;
            } catch (Exception ex) {
                log.warn("markCancelled attempt {} failed runId={}: {}", attempt, runId, ex.getMessage());
                if (attempt == 3) {
                    log.error("markCancelled exhausted retries runId={}", runId, ex);
                } else {
                    try {
                        Thread.sleep(40L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
    }

    public RunProgressView cancelRunFallbackProgress(Long runId) {
        try {
            finalizeUserCancellation(runId);
        } catch (Exception ex) {
            log.error("cancelRunFallback finalize failed runId={}", runId, ex);
        }
        try {
            return runProgress(runId, false);
        } catch (Exception ex) {
            log.error("cancelRunFallback progress failed runId={}", runId, ex);
            return cancelledProgressFallback(runId);
        }
    }

    private RunProgressView cancelledProgressFallback(Long runId) {
        int completed = countCompletedTurns(runId);
        int total = countTotalCases(runId);
        return new RunProgressView(
                runId,
                RunStatus.CANCELLED,
                completed,
                total,
                true,
                false,
                false,
                false,
                "실행이 취소되었습니다. 완료된 질문 이력은 유지됩니다.",
                List.of(),
                true,
                false,
                null);
    }

    public void deleteTurn(Long runId, Long turnId) {
        if (isWorkerActive(runId) || runBackgroundService.isRunning(runId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "평가가 실행 중일 때는 이력을 삭제할 수 없습니다. 일시 중지·취소 후 다시 시도하세요.");
        }
        try {
            runLocker.withRunLock(
                    runId,
                    () -> {
                        try {
                            runTx.deleteTurnFromRun(runId, turnId);
                        } catch (java.util.NoSuchElementException ex) {
                            throw new org.springframework.web.server.ResponseStatusException(
                                    org.springframework.http.HttpStatus.NOT_FOUND, "질문 이력을 찾을 수 없습니다.");
                        }
                        return null;
                    });
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "질문 이력 삭제에 실패했습니다.",
                    ex);
        }
    }

    public void deleteRun(Long runId) {
        runBackgroundService.requestCancel(runId);
        collector.closeRun(runId);
        try {
            runLocker.withRunLock(
                    runId,
                    () -> {
                        try {
                            runTx.deleteRunCascade(runId);
                        } catch (java.util.NoSuchElementException ex) {
                            throw new org.springframework.web.server.ResponseStatusException(
                                    org.springframework.http.HttpStatus.NOT_FOUND,
                                    "평가 실행을 찾을 수 없습니다.");
                        }
                        return null;
                    });
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "평가 실행 삭제에 실패했습니다. 실행 중이면 취소 후 잠시 뒤 다시 시도하세요.",
                    ex);
        }
    }

    public List<ChatTurn> recentTurns() {
        return chatTurnRepository.findAll().stream()
                .sorted((a, b) -> b.getAskedAt().compareTo(a.getAskedAt()))
                .limit(100)
                .toList();
    }
}