package kr.visitkorea.witheval.service.dto;

import kr.visitkorea.witheval.domain.ChatTurn;

public record TurnListItem(ChatTurn turn, TurnScoreSummary scores) {}