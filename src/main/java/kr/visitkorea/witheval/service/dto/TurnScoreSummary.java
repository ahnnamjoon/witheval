package kr.visitkorea.witheval.service.dto;

public record TurnScoreSummary(Integer overallScore, Integer referenceSimilarity, Boolean referenceSimilarityPass) {

    public static TurnScoreSummary empty() {
        return new TurnScoreSummary(null, null, null);
    }
}