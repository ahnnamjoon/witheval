package kr.visitkorea.witheval.service.dto;

public record ReadinessStatus(
        boolean ready,
        boolean databaseOk,
        boolean openAiConfigured,
        boolean evaluationInProgress,
        long activeEvaluationRuns,
        String message) {}