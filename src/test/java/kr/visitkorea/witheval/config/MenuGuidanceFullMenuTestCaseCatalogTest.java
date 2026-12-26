package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MenuGuidanceFullMenuTestCaseCatalogTest {

    @Test
    void all_has100QuestionsWithinChatInputLimit() {
        List<DatalabTestCaseCatalog.Row> rows = MenuGuidanceFullMenuTestCaseCatalog.all();
        assertEquals(MenuGuidanceFullMenuTestCaseCatalog.EXPECTED_CASE_COUNT, rows.size());
        long compound = rows.stream()
                .filter(r -> r.period() != null && !r.period().isBlank())
                .count();
        assertEquals(MenuGuidanceFullMenuTestCaseCatalog.EXPECTED_COMPOUND_MENU_COUNT, compound);
        for (int i = 0; i < rows.size(); i++) {
            String q = rows.get(i).question();
            int len = q.length();
            assertTrue(len > 0 && len <= 100, "#" + (i + 1) + " len=" + len + ": " + q);
            assertFalse(q.contains("AI"), "#" + (i + 1) + ": " + q);
            assertFalse(
                    rows.get(i).menuHint() != null && rows.get(i).menuHint().contains("AI"),
                    "#" + (i + 1) + " menuHint: " + rows.get(i).menuHint());
            var row = rows.get(i);
            assertFalse(containsAi(row.referenceAnswer()), "#" + (i + 1) + " referenceAnswer");
            assertFalse(containsAi(row.datalabMenu()), "#" + (i + 1) + " datalabMenu");
            assertFalse(containsAi(row.datalabTab()), "#" + (i + 1) + " datalabTab");
            assertFalse(containsAi(row.datalabCard()), "#" + (i + 1) + " datalabCard");
        }
    }

    private static boolean containsAi(String s) {
        return s != null && s.contains("AI");
    }
}