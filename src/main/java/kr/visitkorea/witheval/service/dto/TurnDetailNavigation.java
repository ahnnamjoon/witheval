package kr.visitkorea.witheval.service.dto;

import java.util.Optional;

/** 질의응답 상세 화면 이전·다음 이동 */
public record TurnDetailNavigation(
        Optional<Long> previousTurnId,
        Optional<Long> nextTurnId,
        int position,
        int total,
        String scopeLabel) {

    public static TurnDetailNavigation none() {
        return new TurnDetailNavigation(Optional.empty(), Optional.empty(), 0, 0, "");
    }
}