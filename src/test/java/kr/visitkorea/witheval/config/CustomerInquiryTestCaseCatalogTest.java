package kr.visitkorea.witheval.config;

import static org.assertj.core.api.Assertions.assertThat;

import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.junit.jupiter.api.Test;

class CustomerInquiryTestCaseCatalogTest {

    @Test
    void allCasesHaveReferenceAnswers() {
        var rows = CustomerInquiryTestCaseCatalog.all();
        assertThat(rows).hasSize(CustomerInquiryTestCaseCatalog.EXPECTED_CASE_COUNT);
        assertThat(rows).allMatch(r -> r.category() == TestCaseCategory.CUSTOMER_INQUIRY);
        assertThat(rows).allMatch(r -> r.referenceAnswer() != null && !r.referenceAnswer().isBlank());
        assertThat(rows).allMatch(r -> r.judgeContext() != null && r.judgeContext().startsWith("고객문의/"));
    }
}