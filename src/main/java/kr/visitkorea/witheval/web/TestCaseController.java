package kr.visitkorea.witheval.web;

import jakarta.validation.constraints.NotBlank;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import kr.visitkorea.witheval.domain.TestCaseSet;
import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import kr.visitkorea.witheval.service.TestCaseExcelExportService;
import kr.visitkorea.witheval.service.TestCaseSetService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/test-cases")
@Validated
public class TestCaseController {

    private final TestCaseSetRepository setRepository;
    private final TestCaseRepository testCaseRepository;
    private final TestCaseExcelExportService excelExportService;
    private final TestCaseSetService testCaseSetService;

    public TestCaseController(
            TestCaseSetRepository setRepository,
            TestCaseRepository testCaseRepository,
            TestCaseExcelExportService excelExportService,
            TestCaseSetService testCaseSetService) {
        this.setRepository = setRepository;
        this.testCaseRepository = testCaseRepository;
        this.excelExportService = excelExportService;
        this.testCaseSetService = testCaseSetService;
    }

    public record TestCaseForm(
            Long id,
            Long setId,
            @NotBlank String question,
            TestCaseCategory category,
            String expectedRegion,
            String expectedPeriod,
            String expectedMetric,
            String expectedMenuHint,
            String datalabMenu,
            String datalabTab,
            String datalabCard,
            String referenceAnswer,
            String judgeContext) {}

    @GetMapping
    public String list(Model model) {
        model.addAttribute("activeTop", "cases");
        model.addAttribute("activeSide", "sets");
        model.addAttribute("sideMenu", NavMenu.CASES_SIDEBAR);
        model.addAttribute("sideTitle", "테스트케이스");
        var sets = setRepository.findByActiveTrueOrderByCreatedAtDesc();
        model.addAttribute("sets", sets);
        model.addAttribute(
                "caseCounts",
                sets.stream()
                        .collect(java.util.stream.Collectors.toMap(
                                TestCaseSet::getId, s -> testCaseRepository.countBySetIdAndActiveTrue(s.getId()))));
        return "testcases/list";
    }

    @GetMapping("/sets/{setId}")
    public String setDetail(@PathVariable Long setId, Model model) {
        TestCaseSet set = testCaseSetService.requireActiveSet(setId);
        model.addAttribute("activeTop", "cases");
        model.addAttribute("activeSide", "sets");
        model.addAttribute("sideMenu", NavMenu.CASES_SIDEBAR);
        model.addAttribute("sideTitle", "테스트케이스");
        model.addAttribute("set", set);
        model.addAttribute("cases", testCaseRepository.findBySetIdAndActiveTrueOrderByIdAsc(setId));
        model.addAttribute("totalCount", testCaseRepository.countBySetIdAndActiveTrue(setId));
        return "testcases/set-detail";
    }

    @PostMapping("/sets/{setId}/delete")
    public String deleteSet(@PathVariable Long setId, RedirectAttributes redirect) {
        testCaseSetService.deactivateSet(setId);
        redirect.addFlashAttribute(
                "toast", "질문 세트를 삭제했습니다. 기존 평가 이력은 유지되며, 이 세트로는 새 평가를 시작할 수 없습니다.");
        return "redirect:/test-cases";
    }

    @GetMapping("/sets/{setId}/export")
    public ResponseEntity<byte[]> exportSetExcel(@PathVariable Long setId) {
        TestCaseSet set = testCaseSetService.requireActiveSet(setId);
        List<TestCase> cases = testCaseRepository.findBySetIdAndActiveTrueOrderByIdAsc(setId);
        byte[] body = excelExportService.exportActiveCases(set, cases);

        String downloadName = sanitizeFilename(set.getName()) + ".xlsx";
        String asciiFallback = "witheval-testcases.xlsx";
        String encoded = URLEncoder.encode(downloadName, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + asciiFallback + "\"; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(body);
    }

    @GetMapping("/new")
    public String form(Model model) {
        model.addAttribute("activeTop", "cases");
        model.addAttribute("activeSide", "register");
        model.addAttribute("sideMenu", NavMenu.CASES_SIDEBAR);
        model.addAttribute("sideTitle", "테스트케이스");
        model.addAttribute("sets", setRepository.findByActiveTrueOrderByCreatedAtDesc());
        model.addAttribute("editMode", false);
        model.addAttribute(
                "form",
                new TestCaseForm(null, null, "", TestCaseCategory.GENERAL, null, null, null, null, null, null, null, null, null));
        model.addAttribute("categories", TestCaseCategory.values());
        return "testcases/form";
    }

    @GetMapping("/{caseId}/edit")
    public String editForm(@PathVariable Long caseId, Model model) {
        TestCase tc = requireActiveCase(caseId);
        model.addAttribute("activeTop", "cases");
        model.addAttribute("activeSide", "sets");
        model.addAttribute("sideMenu", NavMenu.CASES_SIDEBAR);
        model.addAttribute("sideTitle", "테스트케이스");
        model.addAttribute("sets", setRepository.findByActiveTrueOrderByCreatedAtDesc());
        model.addAttribute("editMode", true);
        model.addAttribute("returnSetId", tc.getSet().getId());
        model.addAttribute("form", toForm(tc));
        model.addAttribute("categories", TestCaseCategory.values());
        return "testcases/form";
    }

    @PostMapping
    public String create(@ModelAttribute TestCaseForm form, RedirectAttributes redirect) {
        TestCaseSet set = setRepository.findById(form.setId()).orElseThrow();
        TestCase tc = new TestCase();
        tc.setSet(set);
        applyForm(tc, form);
        testCaseRepository.save(tc);
        redirect.addFlashAttribute("toast", "테스트케이스를 등록했습니다.");
        return "redirect:/test-cases/sets/" + set.getId();
    }

    @PostMapping("/{caseId}")
    public String update(
            @PathVariable Long caseId, @ModelAttribute TestCaseForm form, RedirectAttributes redirect) {
        TestCase tc = requireActiveCase(caseId);
        if (form.setId() != null && !form.setId().equals(tc.getSet().getId())) {
            TestCaseSet set = setRepository.findById(form.setId()).orElseThrow();
            tc.setSet(set);
        }
        applyForm(tc, form);
        testCaseRepository.save(tc);
        redirect.addFlashAttribute("toast", "테스트케이스를 수정했습니다.");
        return "redirect:/test-cases/sets/" + tc.getSet().getId();
    }

    @PostMapping("/{caseId}/delete")
    public String delete(@PathVariable Long caseId, RedirectAttributes redirect) {
        TestCase tc = requireActiveCase(caseId);
        Long setId = tc.getSet().getId();
        tc.setActive(false);
        testCaseRepository.save(tc);
        redirect.addFlashAttribute("toast", "테스트케이스를 삭제했습니다.");
        return "redirect:/test-cases/sets/" + setId;
    }

    private TestCase requireActiveCase(Long caseId) {
        TestCase tc = testCaseRepository.findById(caseId).orElseThrow();
        if (!tc.isActive()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "테스트케이스를 찾을 수 없습니다.");
        }
        return tc;
    }

    private static TestCaseForm toForm(TestCase tc) {
        return new TestCaseForm(
                tc.getId(),
                tc.getSet().getId(),
                tc.getQuestion(),
                tc.getCategory(),
                tc.getExpectedRegion(),
                tc.getExpectedPeriod(),
                tc.getExpectedMetric(),
                tc.getExpectedMenuHint(),
                tc.getDatalabMenu(),
                tc.getDatalabTab(),
                tc.getDatalabCard(),
                tc.getReferenceAnswer(),
                tc.getJudgeContext());
    }

    private static void applyForm(TestCase tc, TestCaseForm form) {
        tc.setQuestion(form.question());
        tc.setCategory(form.category() != null ? form.category() : TestCaseCategory.GENERAL);
        tc.setExpectedRegion(emptyToNull(form.expectedRegion()));
        tc.setExpectedPeriod(emptyToNull(form.expectedPeriod()));
        tc.setExpectedMetric(emptyToNull(form.expectedMetric()));
        tc.setExpectedMenuHint(emptyToNull(form.expectedMenuHint()));
        tc.setDatalabMenu(emptyToNull(form.datalabMenu()));
        tc.setDatalabTab(emptyToNull(form.datalabTab()));
        tc.setDatalabCard(emptyToNull(form.datalabCard()));
        tc.setReferenceAnswer(emptyToNull(form.referenceAnswer()));
        tc.setJudgeContext(emptyToNull(form.judgeContext()));
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) {
            return "testcases";
        }
        return name.replaceAll("[\\\\/:*?\"<>|]", "_").strip();
    }
}