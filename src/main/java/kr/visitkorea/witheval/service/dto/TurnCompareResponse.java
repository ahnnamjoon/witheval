package kr.visitkorea.witheval.service.dto;

public record TurnCompareResponse(
        boolean sameRun, Long runIdA, Long runIdB, TurnCompareSide left, TurnCompareSide right) {}