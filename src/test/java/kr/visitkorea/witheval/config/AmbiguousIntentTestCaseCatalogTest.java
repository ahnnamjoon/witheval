package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AmbiguousIntentTestCaseCatalogTest {

    @Test
    void hasFiftyQuestionsUnderHundredChars() {
        var rows = AmbiguousIntentTestCaseCatalog.all();
        assertEquals(AmbiguousIntentTestCaseCatalog.EXPECTED_CASE_COUNT, rows.size());
        for (var row : rows) {
            assertTrue(
                    row.question().length() <= 100,
                    () -> "too long (" + row.question().length() + "): " + row.question());
            assertNotNull(row.datalabMenu());
            assertFalse(row.datalabMenu().isBlank(), row.question());
            assertNotNull(row.datalabTab());
            assertNotNull(row.datalabCard());
            assertNotNull(row.referenceAnswer());
            assertFalse(row.referenceAnswer().isBlank(), row.question());
        }
    }

    @Test
    void seoulTouristAmbiguousCaseUsesBigDataPath() {
        var row = AmbiguousIntentTestCaseCatalog.all().stream()
                .filter(r -> r.question().startsWith("서울 26년 5월"))
                .findFirst()
                .orElseThrow();
        assertEquals("빅데이터", row.datalabMenu());
        assertEquals("이동통신", row.datalabTab());
        assertEquals("지역별 방문자수", row.datalabCard());
    }
}