package kr.visitkorea.witheval.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.junit.jupiter.api.Test;

class DatalabMenuAccessPriorityRegistryTest {

    @Test
    void foreignAxis_ranksHigherNumberFirst() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.DATA_DOWNLOAD);
        tc.setExpectedMetric("외국인 방문건수");
        String block = DatalabMenuAccessPriorityRegistry.judgePromptBlock(tc, "제주 외국인 방문");
        int survey = block.indexOf("외래관광객조사(1)");
        int potential = block.indexOf("잠재 방한여행객 조사(5)");
        assertTrue(survey >= 0 && potential >= 0 && survey < potential);
    }

    @Test
    void judgeBlock_mentionsHigherNumberRuleForMenuAndDownload() {
        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.MENU_GUIDANCE);
        tc.setExpectedMetric("외국인 방문건수");
        String block = DatalabMenuAccessPriorityRegistry.judgePromptBlock(tc, "제주 외국인 방문건수 메뉴");
        assertTrue(block.contains("작을수록 우선"));
        assertTrue(block.contains("외국인"));
        assertTrue(block.contains("잠재 방한여행객 조사"));
    }
}