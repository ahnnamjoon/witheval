package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class DatalabPlaywrightSessionTest {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    @Test
    void evaluationChatTitleUsesTestPrefixAndYyMmDdHhMiInKoreaStyle() {
        assertEquals(
                "테스트_2512201348",
                DatalabPlaywrightSession.evaluationChatTitle(
                        ZonedDateTime.of(2025, 12, 20, 13, 48, 0, 0, KOREA)));
        assertEquals(
                "테스트_2601010905",
                DatalabPlaywrightSession.evaluationChatTitle(
                        ZonedDateTime.of(2026, 1, 1, 9, 5, 0, 0, KOREA)));
    }
}