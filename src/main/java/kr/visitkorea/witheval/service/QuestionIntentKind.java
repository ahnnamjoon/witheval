package kr.visitkorea.witheval.service;

/** 사용자 질문의 주된 의도 (데이터랩 AI 검색 피드백·평가용) */
enum QuestionIntentKind {
    MENU_GUIDANCE,
    DATA_DOWNLOAD,
    /** 메뉴 경로와 다운로드 안내를 함께 기대 */
    MIXED
}