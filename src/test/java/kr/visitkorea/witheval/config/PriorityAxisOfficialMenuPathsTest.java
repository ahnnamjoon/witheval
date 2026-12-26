package kr.visitkorea.witheval.config;

import static org.assertj.core.api.Assertions.assertThat;

import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;
import kr.visitkorea.witheval.config.DatalabOfficialPriorityMenus.Binding;
import org.junit.jupiter.api.Test;

/** 우선순위 세트 골든 메뉴가 데이터랩 공식 GNB·고객문의 경로와 어긋나지 않는지 고정 검증. */
class PriorityAxisOfficialMenuPathsTest {

    @Test
    void domesticTelecomUsesBigDataNotRegionalTab() {
        Binding b = DatalabOfficialPriorityMenus.forAxisRank(TopicAxis.DOMESTIC, 2);
        assertThat(b.menu()).isEqualTo("빅데이터");
        assertThat(b.tab()).isEqualTo("이동통신");
        assertThat(b.card()).isEqualTo("지역별 방문자수");
    }

    @Test
    void surveysUseTravelStatusSubmenu() {
        Binding national = DatalabOfficialPriorityMenus.forAxisRank(TopicAxis.DOMESTIC, 1);
        Binding foreign = DatalabOfficialPriorityMenus.forAxisRank(TopicAxis.FOREIGN, 1);
        assertThat(national.menu()).contains("여행실태조사");
        assertThat(foreign.menu()).contains("여행실태조사");
        assertThat(national.tab()).isEqualTo("국민여행조사");
        assertThat(foreign.tab()).isEqualTo("외래관광객조사");
    }

    @Test
    void spendingUsesCreditCardBigData() {
        Binding b = DatalabOfficialPriorityMenus.forAxisRank(TopicAxis.SPENDING, 1);
        assertThat(b.menu()).isEqualTo("빅데이터");
        assertThat(b.tab()).isEqualTo("신용카드");
        assertThat(b.card()).contains("관광지출");
    }

    @Test
    void foreignLatentSurveyUsesDirectStatsGnb() {
        Binding latent = DatalabOfficialPriorityMenus.forAxisRank(TopicAxis.FOREIGN, 5);
        assertThat(latent.menu()).isEqualTo("관광통계/실태조사");
        assertThat(latent.tab()).isEqualTo("잠재 방한여행객 조사");
        assertThat(latent.menu()).doesNotContain("발간보고서");
    }

    @Test
    void lodgingOndaUsesThemeLodgingTravelScreen() {
        Binding onda = DatalabOfficialPriorityMenus.forAxisRank(TopicAxis.LODGING, 1);
        assertThat(onda.menu()).isEqualTo("테마별 분석");
        assertThat(onda.tab()).isEqualTo("숙박여행 현황");
        assertThat(onda.card()).isEqualTo("예약추이");
        assertThat(onda.menuHint()).contains("온다");
    }

    @Test
    void allPriorityCasesPassMenuVerifier() {
        for (TopicAxis axis : TopicAxis.values()) {
            if (axis == TopicAxis.OTHER) {
                continue;
            }
            for (DatalabTestCaseCatalog.Row row : PriorityAxisTestCaseCatalog.forAxis(axis)) {
                DatalabReferencePriorityVerifier.verifyOrThrow(row);
                assertThat(row.datalabMenu()).isNotBlank();
                assertThat(row.datalabTab()).isNotBlank();
                assertThat(row.datalabCard()).isNotBlank();
            }
        }
    }
}