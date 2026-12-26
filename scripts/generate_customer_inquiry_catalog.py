"""Generate CustomerInquiryTestCaseCatalog.java from customer_inquiry_export.json."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JSON_PATH = ROOT / "scripts" / "customer_inquiry_export.json"
JAVA_PATH = (
    ROOT
    / "src/main/java/kr/visitkorea/witheval/config/CustomerInquiryTestCaseCatalog.java"
)
ENUM_PATH = (
    ROOT
    / "src/main/java/kr/visitkorea/witheval/domain/CustomerInquiryTopic.java"
)


def esc_java(s: str) -> str:
    if not s:
        return ""
    return (
        s.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\n", "\\n")
        .replace("\r", "")
    )


def normalize_question(item: dict) -> str:
    title = (item.get("title") or "").strip()
    body = (item.get("body") or "").strip()
    lines = [ln.strip() for ln in body.split("\n") if ln.strip()]
    # drop boilerplate openers
    skip_prefixes = (
        "안녕하세요",
        "한국관광공사",
        "한국관광 데이터랩",
        "다름이 아니라",
    )
    core_lines = []
    for ln in lines:
        if any(ln.startswith(p) for p in skip_prefixes) and len(ln) < 40:
            continue
        core_lines.append(ln)
    text = " ".join(core_lines[:3]) if core_lines else body.replace("\n", " ")
    text = re.sub(r"\s+", " ", text).strip()
    if title and len(title) <= 70 and "?" in title or "문의" in title or "요청" in title:
        q = title
    elif len(text) <= 100:
        q = text
    else:
        q = text[:97] + "..."
    if not q.endswith("?") and not q.endswith("."):
        q = q + "?"
    return q[:120]


def topic_enum_name(label: str, g2: str) -> str:
    mapping = {
        "-": "UNLABELED",
        "오류": "BUG_FIX_STATUS",
        "메뉴 안내": "MENU_GUIDANCE",
        "로그인 오류": "LOGIN_ERROR",
        "MICE 통계": "MICE_STATISTICS",
        "카드 데이터 출처": "CARD_DATA_SOURCE",
        "API 호출 방법 문의": "API_USAGE",
        "API 제공 여부": "API_AVAILABILITY",
        "데이터 변경 여부 문의": "DATA_REVISION",
        "현지인/외지인/외국인 개념": "VISITOR_DEFINITION",
        "관광지 추가 요청": "ATTRACTION_REGISTRATION",
        "관광수요지수 개념 문의": "TOURISM_DEMAND_INDEX",
        "방한여행 트렌드 원문 데이터 요청": "SOCIAL_RAW_DATA",
        "1인/1일 단위 데이터 수요": "PER_CAPITA_DAILY_DATA",
        "숙박/체류시간 데이터 대상 범위": "STAY_DURATION_SCOPE",
        "관광지출액 업종분류 문의": "SPENDING_INDUSTRY_CLASS",
        "방문자수 임의 합산 가능 여부": "VISITOR_SUM_RULE",
        "지역별 비교 데이터 일괄 다운로드": "BULK_REGION_DOWNLOAD",
        "온라인 소비액 개념": "ONLINE_SPENDING_DEFINITION",
        "관광지 단위 데이터 요청": "ATTRACTION_LEVEL_DATA",
        "제공 데이터 범위(기간) 문의": "DATA_PERIOD_SCOPE",
        "외래관광객 조사 결과 문의": "FOREIGN_SURVEY_RESULT",
        "숙박방문자수 집계 방법": "OVERNIGHT_VISITOR_METHOD",
        "동반유형 키워드 정의 문의": "COMPANION_TYPE_DEFINITION",
        "모수 추정 개념": "POPULATION_ESTIMATE",
        "한국관광통계 업데이트 주기": "OFFICIAL_STATS_UPDATE",
        "국가별/지역별 관광소비 일단위 데이터": "DAILY_SPENDING_DATA",
        "제공 불가 데이터 요청": "DATA_NOT_PROVIDED",
        "데이터 업데이트 주기": "BIGDATA_UPDATE_CYCLE",
        "문화관광축제 미해당 축제 분석 방법": "FESTIVAL_ANALYSIS_SCOPE",
        "데이터 다운로드 방법": "DOWNLOAD_HOWTO",
        "데이터 출처 표기": "DATA_CITATION",
        "행정동 개편 관련 문의": "ADMIN_CODE_CHANGE",
        "관광지 영역 문의": "ATTRACTION_BOUNDARY",
        "관광통계 및 빅데이터 차이 문의": "OFFICIAL_VS_BIGDATA",
        "기타 언어 서비스 제공 여부": "I18N_SUPPORT",
        "메뉴간 데이터 차이 사유": "MENU_METRIC_DIFF",
        "비율값 합계 100% 미달/초과 사유": "RATIO_SUM_NOT_100",
        "전국 방문자수 집계 로직": "NATIONAL_VISITOR_AGGREGATION",
    }
    if label in mapping:
        return mapping[label]
    key = re.sub(r"[^0-9A-Za-z가-힣]+", "_", label).strip("_").upper()
    if not key or key == "-":
        key = re.sub(r"[^0-9A-Za-z가-힣]+", "_", (g2 or "기타")).strip("_").upper()
    return key[:60] if key else "OTHER"


def domain_axis(g1: str) -> str:
    if g1 == "회원문의":
        return "MEMBERSHIP"
    if g1 == "기타문의":
        return "OTHER"
    return "DATA"


def subject_axis(g2: str) -> str:
    m = {
        "지역별 분석": "REGIONAL",
        "빅데이터": "BIGDATA",
        "관광통계/실태조사": "OFFICIAL_STATS",
        "국가별 분석": "COUNTRY",
        "관광산업 분석": "INDUSTRY",
        "보고서 요청": "REPORT",
        "기타": "MISC",
    }
    return m.get(g2 or "", "MISC")


def main() -> None:
    items = json.loads(JSON_PATH.read_text(encoding="utf-8"))
    generalizable = [i for i in items if i.get("generalizable") == "O"]
    if not generalizable:
        raise SystemExit("No generalizable rows")

    # collect topics for enum
    topics = {}
    for item in items:
        label = item.get("label") or "-"
        en = topic_enum_name(label, item.get("g2") or "")
        if en not in topics:
            topics[en] = label if label != "-" else f"(미라벨·{item.get('g2')})"

    enum_lines = [
        "package kr.visitkorea.witheval.domain;",
        "",
        "/** 고객문의 게시판 라벨링 카테고리 (엑셀 「카테고리」 열 기반). */",
        "public enum CustomerInquiryTopic {",
    ]
    for en, kr in sorted(topics.items(), key=lambda x: x[0]):
        enum_lines.append(f'    /** {kr} */')
        enum_lines.append(f"    {en},")
    enum_lines.append("    ;")
    enum_lines.append("")
    enum_lines.append("    public static CustomerInquiryTopic fromExcelLabel(String label, String subjectArea) {")
    enum_lines.append('        String raw = label == null || label.isBlank() || "-".equals(label.trim()) ? null : label.trim();')
    enum_lines.append("        if (raw == null) {")
    enum_lines.append("            return UNLABELED;")
    enum_lines.append("        }")
    enum_lines.append("        return switch (raw) {")
    # build reverse map label -> enum
    label_to_enum = {}
    for item in items:
        label = (item.get("label") or "-").strip()
        label_to_enum[label] = topic_enum_name(label, item.get("g2") or "")
    for label, en in sorted(label_to_enum.items(), key=lambda x: x[0]):
        if label == "-":
            continue
        enum_lines.append(f'            case "{esc_java(label)}" -> {en};')
    enum_lines.append("            default -> UNLABELED;")
    enum_lines.append("        };")
    enum_lines.append("    }")
    enum_lines.append("")
    enum_lines.append('    public String koreanLabel() {')
    enum_lines.append("        return switch (this) {")
    for en, kr in sorted(topics.items(), key=lambda x: x[0]):
        enum_lines.append(f'            case {en} -> "{esc_java(kr)}";')
    enum_lines.append("        };")
    enum_lines.append("    }")
    enum_lines.append("}")
    ENUM_PATH.write_text("\n".join(enum_lines) + "\n", encoding="utf-8")

    case_lines = []
    for item in generalizable:
        q = normalize_question(item)
        ans = item.get("answer") or ""
        label = item.get("label") or "-"
        topic = topic_enum_name(label, item.get("g2") or "")
        g1 = item.get("g1") or ""
        g2 = item.get("g2") or ""
        judge = (
            f"고객문의/{domain_axis(g1)}/{subject_axis(g2)}/"
            f"{topic} — 공식 답변 핵심 일치·연락처·제한사항 안내"
        )
        menu_hint = g2 if g2 else None
        case_lines.append(
            f'            new DatalabTestCaseCatalog.Row(\n'
            f"                    TestCaseCategory.CUSTOMER_INQUIRY,\n"
            f'                    "{esc_java(q)}",\n'
            f"                    null,\n"
            f"                    null,\n"
            f"                    null,\n"
            f'                    {"\"" + esc_java(menu_hint) + "\"" if menu_hint else "null"},\n'
            f'                    "{esc_java(judge)}",\n'
            f"                    null,\n"
            f"                    null,\n"
            f"                    null,\n"
            f'                    "{esc_java(ans)}")'
        )

    java = f"""package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.domain.TestCaseCategory;

/**
 * 고객문의 게시판 답변 라벨링 엑셀(2026.01) 중 「일반화 가능여부=O」 {len(generalizable)}건.
 * 참조 답변은 운영팀 실제 답변 원문이며 enricher에서 덮어쓰지 않습니다.
 */
public final class CustomerInquiryTestCaseCatalog {{

    private CustomerInquiryTestCaseCatalog() {{}}

    public static final String SET_NAME = "고객문의 Q&A 평가 {len(generalizable)}건";

    public static final String SET_DESCRIPTION =
            "고객문의 라벨링 v1 — 일반화 가능 55건 (CUSTOMER_INQUIRY, 공식 답변 참조)";

    public static final int EXPECTED_CASE_COUNT = {len(generalizable)};

    public static List<DatalabTestCaseCatalog.Row> all() {{
        List<DatalabTestCaseCatalog.Row> rows = new ArrayList<>(EXPECTED_CASE_COUNT);
        rows.addAll(generalizedCases());
        if (rows.size() != EXPECTED_CASE_COUNT) {{
            throw new IllegalStateException(
                    "Expected " + EXPECTED_CASE_COUNT + " customer inquiry cases, got " + rows.size());
        }}
        return rows.stream().map(DatalabTestCaseReferenceEnricher::enrichPreservingReference).toList();
    }}

    private static List<DatalabTestCaseCatalog.Row> generalizedCases() {{
        return List.of(
{",\n".join(case_lines)}
        );
    }}
}}
"""
    JAVA_PATH.write_text(java, encoding="utf-8")
    print(f"Wrote {JAVA_PATH} ({len(generalizable)} cases)")
    print(f"Wrote {ENUM_PATH} ({len(topics)} topics)")


if __name__ == "__main__":
    main()