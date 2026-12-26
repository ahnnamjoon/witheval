package kr.visitkorea.witheval.service.dto;

import kr.visitkorea.witheval.domain.RunStatus;

public record EvaluationStepResult(
        boolean finished,
        RunStatus runStatus,
        int completed,
        int total,
        String currentQuestion,
        String phase,
        Long turnId,
        boolean collectionError,
        boolean browserAutomation,
        boolean browserHeaded,
        boolean browserSessionOpen,
        Long runId,
        String message,
        Integer overallScore,
        Integer referenceSimilarity,
        Boolean referenceSimilarityPass,
        boolean awaitingFeedbackSelection,
        Long awaitingFeedbackTurnId) {}