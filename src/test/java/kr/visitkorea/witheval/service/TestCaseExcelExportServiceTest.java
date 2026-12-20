package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import kr.visitkorea.witheval.domain.TestCaseSet;
import org.junit.jupiter.api.Test;

class TestCaseExcelExportServiceTest {

    @Test
    void exportProducesXlsx() {
        TestCaseSet set = new TestCaseSet();
        set.setName("데이터랩 AI 검색 평가 110건");

        TestCase tc = new TestCase();
        tc.setCategory(TestCaseCategory.GENERAL);
        tc.setQuestion("질문 예시");

        byte[] bytes = new TestCaseExcelExportService().exportActiveCases(set, List.of(tc));

        assertTrue(bytes.length > 100);
        assertTrue(bytes[0] == 'P' && bytes[1] == 'K');
    }
}