package kr.visitkorea.witheval.domain;

/** 데이터랩 채팅 UI 「답변 피드백」 자동 제출 결과 */
public enum DatalabChatFeedbackStatus {
    /** 중간 유사도 등으로 피드백 제출 대상 아님 */
    NOT_REQUIRED,
    /** 제출 조건 충족했으나 제출하지 않음 (브라우저·UI 없음 등) */
    SKIPPED,
    /** 👍 또는 👎·피드백 입력·보내기 완료 */
    SUBMITTED,
    /** 제출 시도했으나 확인·전송 실패 */
    FAILED
}