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
        /** backgroundActive || browserSessionOpen — 서버에서 실제로 처리 중일 때만 true */
        boolean workerActive,
        String message,
        List<TurnProgressRow> turns,
        boolean datalabChatFeedbackEnabled,
        boolean awaitingFeedbackSelection,
        Long awaitingFeedbackTurnId) {}