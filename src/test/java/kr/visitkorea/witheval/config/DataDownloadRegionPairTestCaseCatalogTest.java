package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class DataDownloadRegionPairTestCaseCatalogTest {

    private static final Pattern PAIR_ID = Pattern.compile("pair=(\\d{2})");

    @Test
    void stripLegacyPaddingRemovesOldLengthFiller() {
        String raw =
                "서울 지역 2025년 1월부터 2026년 6월까지 관광객 수 데이터를 데이터랩에서 받아 주세요."
                        + " 한국관광 데이터랩 빅데이터에서 통계를 받을게요. 업무 보고·분석에 활용할 예정입니다.";
        String cleaned = DataDownloadRegionPairTestCaseCatalog.stripLegacyPadding(raw);
        assertEquals(
                "서울 지역 2025년 1월부터 2026년 6월까지 관광객 수 데이터 다운로드 해줘.",
                cleaned);
    }

    @Test
    void all_has100PairedDownloadQuestions() {
        List<DatalabTestCaseCatalog.Row> rows = DataDownloadRegionPairTestCaseCatalog.all();
        assertEquals(DataDownloadRegionPairTestCaseCatalog.EXPECTED_CASE_COUNT, rows.size());

        for (int i = 0; i < rows.size(); i++) {
            String q = rows.get(i).question();
            int len = q.length();
            assertTrue(len <= 100 && len > 0, "#" + (i + 1) + " len=" + len + ": " + q);
            assertTrue(
                    !q.contains("엑셀"),
                    "#" + (i + 1) + " must not mention 엑셀: " + q);
            assertFalse(q.contains("기간 그대로"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("조회기간 그대로"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("조회 기간은 꼭"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("기준·기간 그대로"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("한국관광 데이터랩 빅데이터에서 통계를"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("업무 보고·분석에 활용"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("데이터랩에서 받아"), "#" + (i + 1) + ": " + q);
            assertFalse(q.contains("추천해주세요"), "#" + (i + 1) + ": " + q);
        }

        for (DatalabTestCaseCatalog.Row row : rows) {
            String period = row.period();
            assertTrue(period.contains("~"), period);
            String[] ym = period.split("~", 2);
            int yearStart = Integer.parseInt(ym[0].substring(0, 4));
            int yearEnd = Integer.parseInt(ym[1].substring(0, 4));
            assertTrue(
                    yearEnd > yearStart,
                    "period must span years: " + period);
        }

        Map<String, List<DatalabTestCaseCatalog.Row>> byPair = new HashMap<>();
        for (DatalabTestCaseCatalog.Row row : rows) {
            String ctx = row.judgeContext();
            Matcher m = PAIR_ID.matcher(ctx);
            assertTrue(m.find(), ctx);
            String pairId = m.group(1);
            byPair.computeIfAbsent(pairId, k -> new java.util.ArrayList<>()).add(row);
        }
        assertEquals(DataDownloadRegionPairTestCaseCatalog.PAIR_COUNT, byPair.size());

        for (var entry : byPair.entrySet()) {
            List<DatalabTestCaseCatalog.Row> pairRows = entry.getValue();
            assertEquals(2, pairRows.size(), "pair " + entry.getKey());
            var a = pairRows.get(0);
            var b = pairRows.get(1);
            assertEquals(a.period(), b.period());
            assertEquals(a.metric(), b.metric());
            assertNotEquals(a.region(), b.region());
            String skA = DataDownloadRegionPairTestCaseCatalog.questionSkeleton(a.question(), a.region());
            String skB = DataDownloadRegionPairTestCaseCatalog.questionSkeleton(b.question(), b.region());
            assertEquals(skA, skB, "pair " + entry.getKey() + " skeleton mismatch");
        }
    }
}