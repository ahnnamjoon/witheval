package kr.visitkorea.witheval.config;

import static org.assertj.core.api.Assertions.assertThat;

import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.junit.jupiter.api.Test;

class PriorityAxisTestCaseCatalogTest {

    @Test
    void fiveAxesProduce150SummaryCases() {
        int total = 0;
        for (TopicAxis axis : TopicAxis.values()) {
            if (axis == TopicAxis.OTHER) {
                continue;
            }
            total += PriorityAxisTestCaseCatalog.forAxis(axis).size();
        }
        assertThat(total).isEqualTo(PriorityAxisTestCaseCatalog.TOTAL_SUMMARY_CASES);
    }

    @Test
    void eachAxisProduces30PriorityCases() {
        for (TopicAxis axis : TopicAxis.values()) {
            if (axis == TopicAxis.OTHER) {
                continue;
            }
            var rows = PriorityAxisTestCaseCatalog.forAxis(axis);
            assertThat(rows).hasSize(PriorityAxisTestCaseCatalog.CASES_PER_AXIS);
            assertThat(rows).allMatch(r -> r.category() == TestCaseCategory.DATA_SOURCE_PRIORITY);
            assertThat(rows).allMatch(r -> r.referenceAnswer() != null && !r.referenceAnswer().isBlank());
            assertThat(rows).allMatch(r -> axis.label().equals(r.metric()));
            rows.forEach(r -> PriorityAxisTestCaseCatalog.assertNaturalQuestionTone(r.question()));
            rows.forEach(PriorityAxisTestCaseCatalog::assertPeriodAlignedWithQuestion);
        }
        assertThat(PriorityAxisTestCaseCatalog.AXIS_SETS).hasSize(5);
    }

    @Test
    void domesticRank2NavQuestionHasNoPinnedPeriod() {
        var rows = PriorityAxisTestCaseCatalog.forAxis(TopicAxis.DOMESTIC);
        var navStyle =
                rows.stream()
                        .filter(r -> r.question().contains("내비 검색"))
                        .findFirst()
                        .orElseThrow();
        assertThat(navStyle.period()).isNull();
        assertThat(navStyle.referenceAnswer()).doesNotContain("기간 「");
    }
}