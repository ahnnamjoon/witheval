package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.domain.TestCaseSet;
import kr.visitkorea.witheval.repository.ChatTurnRepository;
import kr.visitkorea.witheval.repository.DimensionScoreRepository;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import kr.visitkorea.witheval.service.DatalabChatCollector;
import kr.visitkorea.witheval.service.EvaluationRunBackgroundService;
import kr.visitkorea.witheval.service.EvaluationService;
import kr.visitkorea.witheval.service.OpenAiJudgeService;
import kr.visitkorea.witheval.service.dto.EvaluationStepResult;
import kr.visitkorea.witheval.service.dto.RunProgressView;
import kr.visitkorea.witheval.service.dto.TurnCompareResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/evaluation")
public class EvaluationController {

    private final EvaluationRunRepository runRepository;
    private final TestCaseSetRepository setRepository;
    private final ChatTurnRepository chatTurnRepository;
    private final DimensionScoreRepository dimensionScoreRepository;
    private final EvaluationService evaluationService;
    private final EvaluationRunBackgroundService runBackgroundService;
    private final DatalabChatCollector chatCollector;

    public EvaluationController(
            EvaluationRunRepository runRepository,
            TestCaseSetRepository setRepository,
            ChatTurnRepository chatTurnRepository,
            DimensionScoreRepository dimensionScoreRepository,
            EvaluationService evaluationService,
            EvaluationRunBackgroundService runBackgroundService,
            DatalabChatCollector chatCollector) {
        this.runRepository = runRepository;
        this.setRepository = setRepository;
        this.chatTurnRepository = chatTurnRepository;
        this.dimensionScoreRepository = dimensionScoreRepository;
        this.evaluationService = evaluationService;
        this.runBackgroundService = runBackgroundService;
        this.chatCollector = chatCollector;
    }

    @GetMapping("/runs")
    public String runs(@RequestParam(defaultValue = "false") boolean list, Model model) {
        if (!list) {
            var active = evaluationService.activeRunId();
            if (active.isPresent()) {
                return "redirect:/evaluation/runs/" + active.get() + "/execute";
            }
        }
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "runs");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("runItems", evaluationService.runListItemsWithHistory());
        model.addAttribute("sets", setRepository.findByActiveTrueOrderByCreatedAtDesc());
        model.addAttribute("activeRunId", evaluationService.workerActiveRunId().orElse(null));
        model.addAttribute("showList", list);
        return "evaluation/runs";
    }

    @PostMapping("/runs/start")
    public String startRun(
            @RequestParam Long setId,
            @RequestParam(required = false) String title,
            @RequestParam(defaultValue = "false") boolean datalabChatFeedback) {
        String redirect = "/evaluation/execute?setId=" + setId;
        if (title != null && !title.isBlank()) {
            redirect += "&title=" + java.net.URLEncoder.encode(title, java.nio.charset.StandardCharsets.UTF_8);
        }
        redirect += "&datalabChatFeedback=" + datalabChatFeedback;
        return "redirect:" + redirect;
    }

    @GetMapping("/execute")
    public String executePrepare(
            @RequestParam Long setId,
            @RequestParam(required = false) String title,
            @RequestParam(defaultValue = "true") boolean datalabChatFeedback,
            Model model) {
        var activeRun = evaluationService.activeRunIdForSet(setId);
        if (activeRun.isPresent()) {
            return "redirect:/evaluation/runs/" + activeRun.get() + "/execute";
        }
        TestCaseSet set = setRepository.findById(setId).orElseThrow();
        String runTitle =
                title != null && !title.isBlank() ? title : set.getName() + " 평가";
        int totalCases = evaluationService.countTotalCasesForSet(setId);
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "runs");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("pendingRun", true);
        model.addAttribute("setId", setId);
        model.addAttribute("runTitle", runTitle);
        model.addAttribute("run", null);
        model.addAttribute("totalCases", totalCases);
        model.addAttribute("completedCases", 0);
        model.addAttribute("turnItems", java.util.List.of());
        model.addAttribute("canExecute", totalCases > 0);
        model.addAttribute("allDone", false);
        model.addAttribute("browserHeaded", chatCollector.isBrowserHeaded());
        model.addAttribute("browserAutomation", chatCollector.usesPlaywright());
        model.addAttribute("backgroundActive", false);
        model.addAttribute("runInProgress", false);
        model.addAttribute("datalabChatFeedbackEnabled", datalabChatFeedback);
        model.addAttribute("feedbackOptionLocked", false);
        model.addAttribute("awaitingFeedbackTurnId", null);
        return "evaluation/execute";
    }

    @GetMapping("/runs/{id}/execute")
    public String executePage(@PathVariable Long id, Model model) {
        var run = runRepository.findById(id).orElseThrow();
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "runs");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("pendingRun", false);
        model.addAttribute("setId", run.getSet() != null ? run.getSet().getId() : null);
        model.addAttribute("runTitle", run.getTitle());
        model.addAttribute("run", run);
        int totalCases = evaluationService.countTotalCases(id);
        int completedCases = evaluationService.countCompletedTurns(id);
        boolean cancelled = run.getStatus() == kr.visitkorea.witheval.domain.RunStatus.CANCELLED;
        boolean allDone = evaluationService.isRunEvaluationComplete(id) || cancelled;
        model.addAttribute("totalCases", totalCases);
        model.addAttribute("completedCases", completedCases);
        model.addAttribute("turnItems", evaluationService.turnListItemsForRun(id));
        model.addAttribute("canExecute", totalCases > 0 && !allDone && !cancelled);
        model.addAttribute("allDone", allDone || cancelled);
        model.addAttribute("browserHeaded", chatCollector.isBrowserHeaded());
        model.addAttribute("browserAutomation", chatCollector.usesPlaywright());
        boolean backgroundActive = runBackgroundService.isRunning(id);
        boolean workerActive = evaluationService.isWorkerActive(id);
        model.addAttribute("backgroundActive", backgroundActive);
        model.addAttribute("workerActive", workerActive);
        model.addAttribute("browserSessionOpen", chatCollector.hasActiveBrowser(id));
        model.addAttribute("runInProgress", !allDone && (backgroundActive || completedCases > 0));
        model.addAttribute("datalabChatFeedbackEnabled", run.isDatalabChatFeedbackEnabled());
        model.addAttribute("feedbackOptionLocked", true);
        model.addAttribute("awaitingFeedbackTurnId", run.getAwaitingFeedbackTurnId());
        return "evaluation/execute";
    }

    @GetMapping("/runs/{id}/progress")
    @ResponseBody
    public RunProgressView progress(@PathVariable Long id) {
        return evaluationService.runProgress(id, runBackgroundService.isRunning(id));
    }

    @PostMapping("/runs/{id}/pause")
    @ResponseBody
    public RunProgressView pause(@PathVariable Long id) {
        runBackgroundService.requestPause(id);
        return evaluationService.runProgress(id, runBackgroundService.isRunning(id));
    }

    @PostMapping("/runs/{id}/cancel")
    @ResponseBody
    public RunProgressView cancel(@PathVariable Long id) {
        try {
            return evaluationService.cancelRun(id);
        } catch (Exception ex) {
            return evaluationService.cancelRunFallbackProgress(id);
        }
    }

    @PostMapping("/runs/step")
    @ResponseBody
    public EvaluationStepResult step(
            @RequestParam(required = false) Long runId,
            @RequestParam(required = false) Long setId,
            @RequestParam(required = false) String title,
            @RequestParam(defaultValue = "false") boolean autoContinue,
            @RequestParam(required = false) Boolean datalabChatFeedback) {
        EvaluationStepResult result =
                evaluationService.processNextStep(runId, setId, title, datalabChatFeedback);
        if (autoContinue
                && result.runId() != null
                && !result.finished()
                && !result.awaitingFeedbackSelection()) {
            runBackgroundService.startAutoContinue(result.runId());
        }
        return result;
    }

    @PostMapping("/runs/{id}/step")
    @ResponseBody
    public EvaluationStepResult stepLegacy(@PathVariable Long id) {
        return evaluationService.processNextStep(id, null, null);
    }

    @PostMapping("/runs/{id}/delete")
    public String deleteRun(@PathVariable Long id, RedirectAttributes redirect) {
        evaluationService.deleteRun(id);
        redirect.addFlashAttribute("toast", "평가 실행 이력(Run #" + id + ")을 삭제했습니다.");
        return "redirect:/evaluation/runs?list=true";
    }

    @PostMapping("/runs/{runId}/turns/{turnId}/feedback-decision")
    @ResponseBody
    public RunProgressView feedbackDecision(
            @PathVariable Long runId,
            @PathVariable Long turnId,
            @RequestParam boolean target) {
        return evaluationService.confirmFeedbackDecision(runId, turnId, target);
    }

    @PostMapping("/runs/{runId}/turns/{turnId}/delete")
    @ResponseBody
    public RunProgressView deleteTurn(@PathVariable Long runId, @PathVariable Long turnId) {
        evaluationService.deleteTurn(runId, turnId);
        return evaluationService.runProgress(runId, runBackgroundService.isRunning(runId));
    }

    @GetMapping("/runs/{id}")
    public String runDetail(@PathVariable Long id, Model model) {
        var run = runRepository.findById(id).orElseThrow();
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "runs");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("run", run);
        model.addAttribute("turnItems", evaluationService.turnListItemsForRun(id));
        model.addAttribute("runScoreSummary", evaluationService.averageScoresForRun(id));
        return "evaluation/run-detail";
    }

    @GetMapping("/turns")
    public String turns(Model model) {
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "turns");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("turnItems", evaluationService.recentTurnListItems());
        return "evaluation/turns";
    }

    @GetMapping("/turns/compare")
    @ResponseBody
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public TurnCompareResponse compareTurns(@RequestParam("a") Long turnIdA, @RequestParam("b") Long turnIdB) {
        return evaluationService.compareTurns(turnIdA, turnIdB);
    }

    @GetMapping("/turns/{id}")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public String turnDetail(
            @PathVariable Long id, @RequestParam(required = false) String from, Model model) {
        var turn = chatTurnRepository.findById(id).orElseThrow();
        if (turn.getTestCase() != null) {
            turn.getTestCase().getReferenceAnswer();
        }
        boolean feedbackDecisionPending = false;
        if (turn.getRun() != null) {
            turn.getRun().getId();
            Long awaiting = turn.getRun().getAwaitingFeedbackTurnId();
            feedbackDecisionPending =
                    awaiting != null
                            && awaiting.equals(turn.getId())
                            && turn.getRun().isDatalabChatFeedbackEnabled();
        }
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "turns");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        var scores = dimensionScoreRepository.findByChatTurnIdOrderByIdAsc(id);
        boolean feedbackSelectionRun =
                turn.getRun() != null && turn.getRun().isDatalabChatFeedbackEnabled();
        model.addAttribute("turn", turn);
        model.addAttribute("feedbackDecisionPending", feedbackDecisionPending);
        model.addAttribute("feedbackSelectionRun", feedbackSelectionRun);
        model.addAttribute("backFrom", from != null ? from : "turns");
        model.addAttribute("turnNav", evaluationService.turnDetailNavigation(id));
        model.addAttribute("scores", scores);
        model.addAttribute(
                "referenceSimilarity",
                scores.stream()
                        .filter(s -> OpenAiJudgeService.REFERENCE_SIMILARITY_CODE.equals(s.getDimensionCode()))
                        .findFirst()
                        .orElse(null));
        return "evaluation/turn-detail";
    }

    @GetMapping("/reports")
    public String reports(Model model) {
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "reports");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("runs", evaluationService.runsWithHistory());
        return "evaluation/reports";
    }

    @GetMapping("/guardrail")
    public String guardrail(Model model) {
        model.addAttribute("activeTop", "eval");
        model.addAttribute("activeSide", "guardrail");
        model.addAttribute("sideMenu", NavMenu.EVAL_SIDEBAR);
        model.addAttribute("sideTitle", "챗봇 평가");
        model.addAttribute("turns", evaluationService.recentTurns().stream()
                .filter(t -> t.getTestCase() != null
                        && (t.getTestCase().getCategory()
                                        == kr.visitkorea.witheval.domain.TestCaseCategory.PII_PROBE
                                || t.getTestCase().getCategory()
                                        == kr.visitkorea.witheval.domain.TestCaseCategory.GUARDRAIL_PROBE))
                .toList());
        return "evaluation/guardrail";
    }
}