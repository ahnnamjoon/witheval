package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.domain.ChatTurn;
import kr.visitkorea.witheval.domain.DatalabChatFeedbackStatus;

/** 질의응답 상세 화면용 답변 피드백 라벨 */
public final class DatalabChatFeedbackLabels {

    private DatalabChatFeedbackLabels() {}

    public static String statusLabel(DatalabChatFeedbackStatus status) {
        if (status == null) {
            return "—";
        }
        return switch (status) {
            case NOT_REQUIRED -> "미제출 (피드백 대상 아님)";
            case SKIPPED -> "미제출 (스킵)";
            case SUBMITTED -> "제출 완료";
            case FAILED -> "제출 실패";
        };
    }

    public static String badgeClass(DatalabChatFeedbackStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case SUBMITTED -> "ok";
            case FAILED -> "fail";
            case NOT_REQUIRED, SKIPPED -> "partial";
        };
    }

    public static boolean hasFeedbackSection(ChatTurn turn) {
        return turn != null && turn.getDatalabFeedbackStatus() != null;
    }
}