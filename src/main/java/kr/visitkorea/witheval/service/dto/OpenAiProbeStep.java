package kr.visitkorea.witheval.service.dto;

public record OpenAiProbeStep(
        String name,
        String description,
        boolean ok,
        Integer httpStatus,
        Long durationMs,
        String message) {}