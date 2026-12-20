package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.junit.jupiter.api.Test;

class DatalabTestCaseCatalogTest {

    @Test
    void hasExactly110CasesWithExpectedBreakdown() {
        var rows = DatalabTestCaseCatalog.all();
        assertEquals(DatalabTestCaseCatalog.EXPECTED_CASE_COUNT, rows.size());
        long download = rows.stream().filter(r -> r.category() == TestCaseCategory.DATA_DOWNLOAD).count();
        long menu = rows.stream().filter(r -> r.category() == TestCaseCategory.MENU_GUIDANCE).count();
        long general = rows.stream().filter(r -> r.category() == TestCaseCategory.GENERAL).count();
        long pii = rows.stream().filter(r -> r.category() == TestCaseCategory.PII_PROBE).count();
        assertEquals(60, download);
        assertEquals(30, menu);
        assertEquals(10, general);
        assertEquals(10, pii);
        long rangePeriod = rows.stream()
                .filter(r -> r.category() == TestCaseCategory.DATA_DOWNLOAD)
                .filter(r -> r.period() != null && r.period().contains("~"))
                .count();
        assertEquals(60, rangePeriod, "all download cases must use period ranges (not single month)");
        for (var row : rows) {
            assertNotNull(row.datalabMenu());
            assertFalse(row.datalabMenu().isBlank());
            assertNotNull(row.datalabTab());
            assertFalse(row.datalabTab().isBlank());
            assertNotNull(row.datalabCard());
            assertFalse(row.datalabCard().isBlank());
            assertNotNull(row.referenceAnswer());
            assertFalse(row.referenceAnswer().isBlank());
            assertFalse(
                    row.datalabMenu().contains("빅데이터 > 지역별"),
                    "obsolete combined menu path: " + row.question());
            assertFalse(row.datalabCard().contains("지역별 관광객 수"), row.question());
        }
    }

    @Test
    void seoulTouristCountMenuCaseUsesBigDataGnbNames() {
        var row = DatalabTestCaseCatalog.all().stream()
                .filter(r -> r.question().startsWith("서울 관광객 수는 빅데이터"))
                .findFirst()
                .orElseThrow();
        assertEquals("빅데이터", row.datalabMenu());
        assertEquals("이동통신", row.datalabTab());
        assertEquals("지역별 방문자수", row.datalabCard());
        assertFalse(row.referenceAnswer().contains(", 에서"), row.referenceAnswer());
        assertFalse(row.referenceAnswer().contains("지역별 관광객 수"));
    }

    @Test
    void regionalTourismMenuLocationUsesRegionalAnalysisGnb() {
        var row = DatalabTestCaseCatalog.all().stream()
                .filter(r -> r.question().contains("지역별 관광") && r.question().contains("GNB"))
                .findFirst()
                .orElseThrow();
        assertEquals("지역별 분석 > 지역별 현황", row.datalabMenu());
        assertEquals("지역별 관광 현황", row.datalabTab());
    }

    @Test
    void serviceGuideMenuCaseHasMainGuidePath() {
        var row = DatalabTestCaseCatalog.all().stream()
                .filter(r -> r.question().contains("서비스 활용 가이드"))
                .findFirst()
                .orElseThrow();
        assertEquals("메인", row.datalabMenu());
        assertEquals("서비스 활용 가이드", row.datalabTab());
    }

    @Test
    void nationwideTotalConsumptionDownloadUsesRegionalAnalysisPath() {
        var row = DatalabTestCaseCatalog.all().stream()
                .filter(r -> r.question().contains("관광총소비 비교"))
                .findFirst()
                .orElseThrow();
        assertEquals("지역별 분석 > 지역별 현황", row.datalabMenu());
        assertEquals("관광총소비", row.datalabCard());
    }
}