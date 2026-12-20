package kr.visitkorea.witheval.service.dto;

import java.time.Instant;
import java.util.List;

public record OpenAiHealthReport(
        Instant checkedAt,
        boolean overallOk,
        String baseUrl,
        String model,
        String apiModel,
        String apiKeyHint,
        List<OpenAiProbeStep> steps) {}