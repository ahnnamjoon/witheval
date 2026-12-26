package kr.visitkorea.witheval.service.dto;

public record TurnProgressRow(
        int index,
        Long turnId,
        String categoryLabel,
        String question,
        String latencySec,
        boolean collectionError,
        Integer overallScore,
        Integer referenceSimilarity,
        Boolean referenceSimilarityPass,
        Boolean datalabFeedbackTarget,
        boolean awaitingFeedbackDecision) {}