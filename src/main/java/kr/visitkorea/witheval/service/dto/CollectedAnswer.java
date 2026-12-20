package kr.visitkorea.witheval.service.dto;

public record CollectedAnswer(String answerText, long latencyMs, String rawHint) {}