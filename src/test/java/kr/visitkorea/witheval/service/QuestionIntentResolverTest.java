package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.junit.jupiter.api.Test;

class QuestionIntentResolverTest {

    @Test
    void categoryMenuGuidanceWins() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.MENU_GUIDANCE);
        assertEquals(
                QuestionIntentKind.MENU_GUIDANCE,
                QuestionIntentResolver.resolve(tc, "데이터 다운로드 해줘"));
    }

    @Test
    void ambiguousQuestionWithDownloadAndMenuIsMixed() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.GENERAL);
        assertEquals(
                QuestionIntentKind.MIXED,
                QuestionIntentResolver.resolve(
                        tc, "부산 관광소비 12월 데이터 파일도 필요한데 메뉴부터 알려줘"));
    }

    @Test
    void downloadToneQuestion() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.GENERAL);
        assertEquals(
                QuestionIntentKind.DATA_DOWNLOAD,
                QuestionIntentResolver.resolve(tc, "서울 관광객 수 엑셀 다운로드 해줘"));
    }
}