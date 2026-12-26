package kr.visitkorea.witheval.config.support;

import java.util.List;
import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry.TopicAxis;

/** 운영 우선순위 Binding별 포털 HTML에서 반드시 보여야 하는 GNB·화면 라벨. */
public final class DatalabOfficialPriorityGnbSpecs {

    private DatalabOfficialPriorityGnbSpecs() {}

    public record GnbSpec(TopicAxis axis, int rank, String portalPath, List<String> requiredLabels) {}

    public static List<GnbSpec> all() {
        return List.of(
                spec(TopicAxis.DOMESTIC, 1, "/datalab/portal/ts/getDomTourExmn.do", "여행실태조사", "국민여행조사"),
                spec(
                        TopicAxis.DOMESTIC,
                        2,
                        "/datalab/portal/bda/getMetcoAna.do",
                        "빅데이터",
                        "이동통신",
                        "지역별 방문자수"),
                spec(
                        TopicAxis.DOMESTIC,
                        3,
                        "/datalab/portal/bda/getTourVisitCnt.do",
                        "빅데이터",
                        "내비게이션",
                        "지역별 관광지 검색순위"),
                spec(TopicAxis.FOREIGN, 1, "/datalab/portal/ts/getOseaTourExmn.do", "여행실태조사", "외래관광객조사"),
                spec(
                        TopicAxis.FOREIGN,
                        2,
                        "/datalab/portal/bda/getMetcoAna.do",
                        "빅데이터",
                        "이동통신",
                        "지역별 방문자수"),
                spec(
                        TopicAxis.FOREIGN,
                        3,
                        "/datalab/portal/bda/getTourVisitCnt.do",
                        "빅데이터",
                        "내비게이션",
                        "지역별 관광지 검색순위"),
                spec(
                        TopicAxis.FOREIGN,
                        4,
                        "/site/portal/ex/bbs/List.do?cbIdx=1603",
                        "관광통계/발간보고서",
                        "발간보고서"),
                spec(
                        TopicAxis.FOREIGN,
                        5,
                        "/datalab/portal/ts/getPotTourExmn.do",
                        "관광통계/실태조사",
                        "잠재 방한여행객 조사"),
                spec(
                        TopicAxis.SPENDING,
                        1,
                        "/datalab/portal/bda/getByLocgoCnsmAmt.do",
                        "빅데이터",
                        "신용카드",
                        "지역별 관광지출액"),
                spec(
                        TopicAxis.MICE,
                        1,
                        "/site/portal/ex/bbs/List.do?cbIdx=1603",
                        "관광통계/발간보고서",
                        "발간보고서"),
                spec(
                        TopicAxis.MICE,
                        2,
                        "/site/portal/ex/bbs/List.do?cbIdx=1603",
                        "관광통계/발간보고서",
                        "발간보고서"),
                spec(
                        TopicAxis.MICE,
                        3,
                        "/site/portal/ex/bbs/List.do?cbIdx=1603",
                        "관광통계/발간보고서",
                        "발간보고서"),
                spec(
                        TopicAxis.LODGING,
                        1,
                        "/datalab/portal/bzm/getLodgeStatus.do",
                        "테마별 분석",
                        "숙박여행 현황"),
                spec(
                        TopicAxis.LODGING,
                        2,
                        "/datalab/portal/loc/getAreaDataForm.do",
                        "지역별 분석",
                        "숙박/체류시간"),
                spec(
                        TopicAxis.LODGING,
                        3,
                        "/datalab/portal/bzm/getBzmanLodgForm.do",
                        "관광산업 분석",
                        "숙박업종별 세부현황"));
    }

    private static GnbSpec spec(TopicAxis axis, int rank, String path, String... labels) {
        return new GnbSpec(axis, rank, path, List.of(labels));
    }
}