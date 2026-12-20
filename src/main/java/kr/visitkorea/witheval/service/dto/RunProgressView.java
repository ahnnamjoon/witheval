package kr.visitkorea.witheval.service.dto;

import java.util.List;
import kr.visitkorea.witheval.domain.RunStatus;

public record RunProgressView(
        Long runId,
        RunStatus runStatus,
        int completed,
        int total,
        boolean finished,
        boolean backgroundActive,
        boolean browserSessionOpen,
        String message,
        List<TurnProgressRow> turns) {}