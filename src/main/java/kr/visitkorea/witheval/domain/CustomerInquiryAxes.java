package kr.visitkorea.witheval.domain;

/**
 * 고객문의 엑셀 「구분1」「구분2」 기반 축. 평가 케이스 judgeContext에 {@code 고객문의/DOMAIN/SUBJECT/TOPIC} 형태로 포함됩니다.
 */
public final class CustomerInquiryAxes {

    private CustomerInquiryAxes() {}

    /** 엑셀 구분1 */
    public enum Domain {
        DATA,
        MEMBERSHIP,
        OTHER
    }

    /** 엑셀 구분2 */
    public enum Subject {
        REGIONAL,
        BIGDATA,
        OFFICIAL_STATS,
        COUNTRY,
        INDUSTRY,
        REPORT,
        MISC
    }

    public static Domain domainFromExcel(String g1) {
        if ("회원문의".equals(g1)) {
            return Domain.MEMBERSHIP;
        }
        if ("기타문의".equals(g1)) {
            return Domain.OTHER;
        }
        return Domain.DATA;
    }

    public static Subject subjectFromExcel(String g2) {
        if (g2 == null || g2.isBlank()) {
            return Subject.MISC;
        }
        return switch (g2.trim()) {
            case "지역별 분석" -> Subject.REGIONAL;
            case "빅데이터" -> Subject.BIGDATA;
            case "관광통계/실태조사" -> Subject.OFFICIAL_STATS;
            case "국가별 분석" -> Subject.COUNTRY;
            case "관광산업 분석" -> Subject.INDUSTRY;
            case "보고서 요청" -> Subject.REPORT;
            default -> Subject.MISC;
        };
    }
}