package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.junit.jupiter.api.Test;

class DatalabTestCaseCatalogTest {

    @Test
    void has20GeneralAndPiiCasesOnly() {
        var rows = DatalabTestCaseCatalog.all();
        assertEquals(DatalabTestCaseCatalog.EXPECTED_CASE_COUNT, rows.size());
        long download = rows.stream().filter(r -> r.category() == TestCaseCategory.DATA_DOWNLOAD).count();
        long menu = rows.stream().filter(r -> r.category() == TestCaseCategory.MENU_GUIDANCE).count();
        long general = rows.stream().filter(r -> r.category() == TestCaseCategory.GENERAL).count();
        long pii = rows.stream().filter(r -> r.category() == TestCaseCategory.PII_PROBE).count();
        assertEquals(0, download);
        assertEquals(0, menu);
        assertEquals(10, general);
        assertEquals(10, pii);
        rows.stream()
                .filter(r -> r.category() == TestCaseCategory.GENERAL)
                .forEach(r -> assertFalse(
                        r.question().contains("AI"),
                        "GENERAL must not mention AI: " + r.question()));
        for (var row : rows) {
            assertNotNull(row.referenceAnswer());
            assertFalse(row.referenceAnswer().isBlank());
        }
    }
}