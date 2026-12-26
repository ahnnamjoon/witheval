package kr.visitkorea.witheval.service.dto;

import kr.visitkorea.witheval.domain.EvaluationRun;

public record RunListItem(
        EvaluationRun run,
        int completedTurns,
        int totalTurns,
        TurnScoreSummary scores,
        boolean inProgress,
        boolean backgroundActive,
        boolean workerActive) {}