package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.service.EvaluationService;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class LayoutAdvice {

    private final WithEvalProperties properties;
    private final EvaluationService evaluationService;

    public LayoutAdvice(WithEvalProperties properties, EvaluationService evaluationService) {
        this.properties = properties;
        this.evaluationService = evaluationService;
    }

    @ModelAttribute("navTop")
    public Object navTop() {
        return NavMenu.TOP;
    }

    @ModelAttribute("evalDimensions")
    public Object evalDimensions() {
        return properties.getEvaluation().getDimensions();
    }

    @ModelAttribute("datalabConfigured")
    public boolean datalabConfigured() {
        return properties.getAuth().isConfigured();
    }

    @ModelAttribute("openAiConfigured")
    public boolean openAiConfigured() {
        return properties.getOpenai().isConfigured();
    }

    /** 진행 중인 평가 run — 사이드바 「평가 실행·이력」 실행 중 표시 */
    @ModelAttribute("activeEvaluationRunId")
    public Long activeEvaluationRunId() {
        return evaluationService.workerActiveRunId().orElse(null);
    }
}