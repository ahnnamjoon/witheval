package kr.visitkorea.witheval.web;

public final class NavMenu {

    private NavMenu() {}

    public record TopItem(String id, String label, String path) {}

    public record SideItem(String id, String label, String path) {}

    public static final java.util.List<TopItem> TOP = java.util.List.of(
            new TopItem("home", "홈", "/"),
            new TopItem("eval", "챗봇 평가", "/evaluation/runs"),
            new TopItem("cases", "테스트케이스", "/test-cases"),
            new TopItem("settings", "설정", "/settings")
    );

    public static final java.util.List<SideItem> EVAL_SIDEBAR = java.util.List.of(
            new SideItem("runs", "평가 실행·이력", "/evaluation/runs"),
            new SideItem("turns", "질의응답 이력", "/evaluation/turns"),
            new SideItem("reports", "분석 보고서", "/evaluation/reports"),
            new SideItem("guardrail", "가드레일·PII 검증", "/evaluation/guardrail")
    );

    public static final java.util.List<SideItem> CASES_SIDEBAR = java.util.List.of(
            new SideItem("sets", "질문 세트 관리", "/test-cases"),
            new SideItem("register", "테스트케이스 등록", "/test-cases/new")
    );

    public static final java.util.List<SideItem> SETTINGS_SIDEBAR = java.util.List.of(
            new SideItem("conn", "데이터랩·API 연결", "/settings"),
            new SideItem("openai", "OpenAI API 진단", "/settings/openai"),
            new SideItem("rubric", "평가 루브릭", "/settings/rubric")
    );
}