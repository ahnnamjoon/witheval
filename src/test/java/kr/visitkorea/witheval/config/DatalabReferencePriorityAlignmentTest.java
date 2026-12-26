package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;
import org.junit.jupiter.api.Test;

class DatalabReferencePriorityAlignmentTest {

    @Test
    void priorityAxisCatalogReferences_matchExpectedRanks() {
        List<DatalabTestCaseCatalog.Row> rows = new ArrayList<>();
        for (TopicAxis axis : TopicAxis.values()) {
            if (axis == TopicAxis.OTHER) {
                continue;
            }
            rows.addAll(PriorityAxisTestCaseCatalog.forAxis(axis));
        }

        List<String> failures = new ArrayList<>();
        for (DatalabTestCaseCatalog.Row row : rows) {
            try {
                DatalabReferencePriorityVerifier.verifyOrThrow(row);
            } catch (IllegalStateException ex) {
                failures.add(ex.getMessage());
            }
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " reference(s) off priority rank:\n" + failures.get(0));
        }
    }

    @Test
    void spendingAxis_alwaysCreditCardRank1() {
        PriorityAxisTestCaseCatalog.forAxis(TopicAxis.SPENDING).forEach(
                r -> {
                    if (!r.referenceAnswer().contains("신용카드")) {
                        throw new AssertionError("Expected 신용카드: " + r.question());
                    }
                });
    }
}