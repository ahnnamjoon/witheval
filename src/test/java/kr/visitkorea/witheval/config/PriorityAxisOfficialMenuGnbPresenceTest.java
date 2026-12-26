package kr.visitkorea.witheval.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;
import kr.visitkorea.witheval.config.DatalabOfficialPriorityMenus.Binding;
import kr.visitkorea.witheval.config.support.DatalabOfficialPriorityGnbSpecs;
import kr.visitkorea.witheval.config.support.DatalabOfficialPriorityGnbSpecs.GnbSpec;
import kr.visitkorea.witheval.config.support.DatalabPortalHtmlFetcher;
import org.junit.jupiter.api.Test;

/**
 * 우선순위 골든 메뉴·탭·카드 명칭이 데이터랩 포털 GNB(대표 화면 HTML)에 실제로 있는지 검증.
 * 네트워크·포털 장애 시 해당 spec만 건너뜁니다.
 */
class PriorityAxisOfficialMenuGnbPresenceTest {

    @Test
    void eachPriorityBinding_hasLabelsOnLivePortal() throws Exception {
        List<String> failures = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (GnbSpec spec : DatalabOfficialPriorityGnbSpecs.all()) {
            String html;
            try {
                html = DatalabPortalHtmlFetcher.fetchPath(spec.portalPath());
            } catch (IOException | InterruptedException ex) {
                skipped.add(
                        spec.axis().label()
                                + " rank "
                                + spec.rank()
                                + " "
                                + spec.portalPath()
                                + ": "
                                + ex.getMessage());
                continue;
            }
            Binding binding = DatalabOfficialPriorityMenus.forAxisRank(spec.axis(), spec.rank());
            for (String label : spec.requiredLabels()) {
                if (!html.contains(label)) {
                    failures.add(
                            spec.axis().label()
                                    + " rank "
                                    + spec.rank()
                                    + " missing 「"
                                    + label
                                    + "」 on "
                                    + spec.portalPath()
                                    + " (binding menu="
                                    + binding.menu()
                                    + ", tab="
                                    + binding.tab()
                                    + ", card="
                                    + binding.card()
                                    + ")");
                }
            }
            assertBindingFieldsMatchPortal(binding, spec, html, failures);
        }
        assumeTrue(
                skipped.size() < DatalabOfficialPriorityGnbSpecs.all().size(),
                "All GNB audits skipped (portal unreachable): " + skipped);
        assertThat(failures).as("GNB label mismatches against live portal").isEmpty();
    }

    private static void assertBindingFieldsMatchPortal(
            Binding binding, GnbSpec spec, String html, List<String> failures) {
        if (spec.axis() == TopicAxis.LODGING && (spec.rank() == 1 || spec.rank() == 2)) {
            return;
        }
        if (isPublishedReportBinding(spec.axis(), spec.rank())) {
            return;
        }
        for (String field : List.of(binding.menu(), binding.tab(), binding.card())) {
            if (field == null || field.isBlank() || field.equals("—")) {
                continue;
            }
            for (String part : field.split(">")) {
                String token = part.trim();
                if (token.length() < 2) {
                    continue;
                }
                if (!html.contains(token)) {
                    failures.add(
                            spec.axis().label()
                                    + " rank "
                                    + spec.rank()
                                    + " binding token not in HTML: 「"
                                    + token
                                    + "」");
                }
            }
        }
    }

    private static boolean isPublishedReportBinding(TopicAxis axis, int rank) {
        if (axis == TopicAxis.MICE) {
            return true;
        }
        return axis == TopicAxis.FOREIGN && rank == 4;
    }
}