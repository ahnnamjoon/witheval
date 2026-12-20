package kr.visitkorea.witheval.service.dto;

public record TurnCompareSide(
        int index,
        Long turnId,
        Long runId,
        String categoryLabel,
        String expectedRegion,
        String expectedPeriod,
        String expectedMetric,
        String menuPath,
        String question,
        String referenceAnswer,
        String answer,
        String collectionError,
        Integer overallScore,
        Integer referenceSimilarity,
        Boolean referenceSimilarityPass) {}