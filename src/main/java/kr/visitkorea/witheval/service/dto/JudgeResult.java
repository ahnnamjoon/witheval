package kr.visitkorea.witheval.service.dto;

import java.util.List;

public record JudgeResult(
        List<DimensionVerdict> dimensions,
        Integer overallScore,
        Boolean overallPass,
        String summary) {

    public record DimensionVerdict(
            String code, String name, Integer score, Boolean passed, String rationale) {}
}