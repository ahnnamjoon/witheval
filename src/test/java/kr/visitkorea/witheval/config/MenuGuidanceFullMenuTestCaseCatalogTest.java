package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MenuGuidanceFullMenuTestCaseCatalogTest {

    @Test
    void all_has100QuestionsInLengthRange() {
        List<DatalabTestCaseCatalog.Row> rows = MenuGuidanceFullMenuTestCaseCatalog.all();
        assertEquals(MenuGuidanceFullMenuTestCaseCatalog.EXPECTED_CASE_COUNT, rows.size());
        for (int i = 0; i < rows.size(); i++) {
            String q = rows.get(i).question();
            int len = q.length();
            assertTrue(
                    len >= 80 && len <= 100,
                    "#" + (i + 1) + " len=" + len + ": " + q);
        }
    }
}