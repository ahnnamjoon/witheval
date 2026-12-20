package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import kr.visitkorea.witheval.service.EvaluationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final TestCaseSetRepository setRepository;
    private final TestCaseRepository testCaseRepository;
    private final EvaluationService evaluationService;

    public HomeController(
            TestCaseSetRepository setRepository,
            TestCaseRepository testCaseRepository,
            EvaluationService evaluationService) {
        this.setRepository = setRepository;
        this.testCaseRepository = testCaseRepository;
        this.evaluationService = evaluationService;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("activeTop", "home");
        model.addAttribute("setCount", setRepository.count());
        model.addAttribute("caseCount", testCaseRepository.count());
        var runsWithHistory = evaluationService.runsWithHistory();
        model.addAttribute("runCount", runsWithHistory.size());
        model.addAttribute("recentRuns", runsWithHistory.stream().limit(5).toList());
        return "home";
    }
}