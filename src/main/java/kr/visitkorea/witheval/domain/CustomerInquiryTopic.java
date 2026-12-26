package kr.visitkorea.witheval.domain;

/** 고객문의 게시판 라벨링 카테고리 (엑셀 「카테고리」 열 기반). */
public enum CustomerInquiryTopic {
    /** 행정동 개편 관련 문의 */
    ADMIN_CODE_CHANGE,
    /** API 제공 여부 */
    API_AVAILABILITY,
    /** API 호출 방법 문의 */
    API_USAGE,
    /** 관광지 영역 문의 */
    ATTRACTION_BOUNDARY,
    /** 관광지 단위 데이터 요청 */
    ATTRACTION_LEVEL_DATA,
    /** 관광지 추가 요청 */
    ATTRACTION_REGISTRATION,
    /** 데이터 업데이트 주기 */
    BIGDATA_UPDATE_CYCLE,
    /** 오류 */
    BUG_FIX_STATUS,
    /** 지역별 비교 데이터 일괄 다운로드 */
    BULK_REGION_DOWNLOAD,
    /** 카드 데이터 출처 */
    CARD_DATA_SOURCE,
    /** 동반유형 키워드 정의 문의 */
    COMPANION_TYPE_DEFINITION,
    /** 국가별/지역별 관광소비 일단위 데이터 */
    DAILY_SPENDING_DATA,
    /** 데이터 출처 표기 */
    DATA_CITATION,
    /** 제공 불가 데이터 요청 */
    DATA_NOT_PROVIDED,
    /** 제공 데이터 범위(기간) 문의 */
    DATA_PERIOD_SCOPE,
    /** 데이터 변경 여부 문의 */
    DATA_REVISION,
    /** 데이터 다운로드 방법 */
    DOWNLOAD_HOWTO,
    /** 문화관광축제 미해당 축제 분석 방법 */
    FESTIVAL_ANALYSIS_SCOPE,
    /** 외래관광객 조사 결과 문의 */
    FOREIGN_SURVEY_RESULT,
    /** 기타 언어 서비스 제공 여부 */
    I18N_SUPPORT,
    /** 로그인 오류 */
    LOGIN_ERROR,
    /** 메뉴 안내 */
    MENU_GUIDANCE,
    /** 메뉴간 데이터 차이 사유 */
    MENU_METRIC_DIFF,
    /** MICE 통계 */
    MICE_STATISTICS,
    /** 전국 방문자수 집계 로직 */
    NATIONAL_VISITOR_AGGREGATION,
    /** 한국관광통계 업데이트 주기 */
    OFFICIAL_STATS_UPDATE,
    /** 관광통계 및 빅데이터 차이 문의 */
    OFFICIAL_VS_BIGDATA,
    /** 온라인 소비액 개념 */
    ONLINE_SPENDING_DEFINITION,
    /** 숙박방문자수 집계 방법 */
    OVERNIGHT_VISITOR_METHOD,
    /** 1인/1일 단위 데이터 수요 */
    PER_CAPITA_DAILY_DATA,
    /** 모수 추정 개념 */
    POPULATION_ESTIMATE,
    /** 비율값 합계 100% 미달/초과 사유 */
    RATIO_SUM_NOT_100,
    /** 방한여행 트렌드 원문 데이터 요청 */
    SOCIAL_RAW_DATA,
    /** 관광지출액 업종분류 문의 */
    SPENDING_INDUSTRY_CLASS,
    /** 숙박/체류시간 데이터 대상 범위 */
    STAY_DURATION_SCOPE,
    /** 관광수요지수 개념 문의 */
    TOURISM_DEMAND_INDEX,
    /** (미라벨·관광통계/실태조사) */
    UNLABELED,
    /** 현지인/외지인/외국인 개념 */
    VISITOR_DEFINITION,
    /** 방문자수 임의 합산 가능 여부 */
    VISITOR_SUM_RULE,
    ;

    public static CustomerInquiryTopic fromExcelLabel(String label, String subjectArea) {
        String raw = label == null || label.isBlank() || "-".equals(label.trim()) ? null : label.trim();
        if (raw == null) {
            return UNLABELED;
        }
        return switch (raw) {
            case "1인/1일 단위 데이터 수요" -> PER_CAPITA_DAILY_DATA;
            case "API 제공 여부" -> API_AVAILABILITY;
            case "API 호출 방법 문의" -> API_USAGE;
            case "MICE 통계" -> MICE_STATISTICS;
            case "관광수요지수 개념 문의" -> TOURISM_DEMAND_INDEX;
            case "관광지 단위 데이터 요청" -> ATTRACTION_LEVEL_DATA;
            case "관광지 영역 문의" -> ATTRACTION_BOUNDARY;
            case "관광지 추가 요청" -> ATTRACTION_REGISTRATION;
            case "관광지출액 업종분류 문의" -> SPENDING_INDUSTRY_CLASS;
            case "관광통계 및 빅데이터 차이 문의" -> OFFICIAL_VS_BIGDATA;
            case "국가별/지역별 관광소비 일단위 데이터" -> DAILY_SPENDING_DATA;
            case "기타 언어 서비스 제공 여부" -> I18N_SUPPORT;
            case "데이터 다운로드 방법" -> DOWNLOAD_HOWTO;
            case "데이터 변경 여부 문의" -> DATA_REVISION;
            case "데이터 업데이트 주기" -> BIGDATA_UPDATE_CYCLE;
            case "데이터 출처 표기" -> DATA_CITATION;
            case "동반유형 키워드 정의 문의" -> COMPANION_TYPE_DEFINITION;
            case "로그인 오류" -> LOGIN_ERROR;
            case "메뉴 안내" -> MENU_GUIDANCE;
            case "메뉴간 데이터 차이 사유" -> MENU_METRIC_DIFF;
            case "모수 추정 개념" -> POPULATION_ESTIMATE;
            case "문화관광축제 미해당 축제 분석 방법" -> FESTIVAL_ANALYSIS_SCOPE;
            case "방문자수 임의 합산 가능 여부" -> VISITOR_SUM_RULE;
            case "방한여행 트렌드 원문 데이터 요청" -> SOCIAL_RAW_DATA;
            case "비율값 합계 100% 미달/초과 사유" -> RATIO_SUM_NOT_100;
            case "숙박/체류시간 데이터 대상 범위" -> STAY_DURATION_SCOPE;
            case "숙박방문자수 집계 방법" -> OVERNIGHT_VISITOR_METHOD;
            case "오류" -> BUG_FIX_STATUS;
            case "온라인 소비액 개념" -> ONLINE_SPENDING_DEFINITION;
            case "외래관광객 조사 결과 문의" -> FOREIGN_SURVEY_RESULT;
            case "전국 방문자수 집계 로직" -> NATIONAL_VISITOR_AGGREGATION;
            case "제공 데이터 범위(기간) 문의" -> DATA_PERIOD_SCOPE;
            case "제공 불가 데이터 요청" -> DATA_NOT_PROVIDED;
            case "지역별 비교 데이터 일괄 다운로드" -> BULK_REGION_DOWNLOAD;
            case "카드 데이터 출처" -> CARD_DATA_SOURCE;
            case "한국관광통계 업데이트 주기" -> OFFICIAL_STATS_UPDATE;
            case "행정동 개편 관련 문의" -> ADMIN_CODE_CHANGE;
            case "현지인/외지인/외국인 개념" -> VISITOR_DEFINITION;
            default -> UNLABELED;
        };
    }

    public String koreanLabel() {
        return switch (this) {
            case ADMIN_CODE_CHANGE -> "행정동 개편 관련 문의";
            case API_AVAILABILITY -> "API 제공 여부";
            case API_USAGE -> "API 호출 방법 문의";
            case ATTRACTION_BOUNDARY -> "관광지 영역 문의";
            case ATTRACTION_LEVEL_DATA -> "관광지 단위 데이터 요청";
            case ATTRACTION_REGISTRATION -> "관광지 추가 요청";
            case BIGDATA_UPDATE_CYCLE -> "데이터 업데이트 주기";
            case BUG_FIX_STATUS -> "오류";
            case BULK_REGION_DOWNLOAD -> "지역별 비교 데이터 일괄 다운로드";
            case CARD_DATA_SOURCE -> "카드 데이터 출처";
            case COMPANION_TYPE_DEFINITION -> "동반유형 키워드 정의 문의";
            case DAILY_SPENDING_DATA -> "국가별/지역별 관광소비 일단위 데이터";
            case DATA_CITATION -> "데이터 출처 표기";
            case DATA_NOT_PROVIDED -> "제공 불가 데이터 요청";
            case DATA_PERIOD_SCOPE -> "제공 데이터 범위(기간) 문의";
            case DATA_REVISION -> "데이터 변경 여부 문의";
            case DOWNLOAD_HOWTO -> "데이터 다운로드 방법";
            case FESTIVAL_ANALYSIS_SCOPE -> "문화관광축제 미해당 축제 분석 방법";
            case FOREIGN_SURVEY_RESULT -> "외래관광객 조사 결과 문의";
            case I18N_SUPPORT -> "기타 언어 서비스 제공 여부";
            case LOGIN_ERROR -> "로그인 오류";
            case MENU_GUIDANCE -> "메뉴 안내";
            case MENU_METRIC_DIFF -> "메뉴간 데이터 차이 사유";
            case MICE_STATISTICS -> "MICE 통계";
            case NATIONAL_VISITOR_AGGREGATION -> "전국 방문자수 집계 로직";
            case OFFICIAL_STATS_UPDATE -> "한국관광통계 업데이트 주기";
            case OFFICIAL_VS_BIGDATA -> "관광통계 및 빅데이터 차이 문의";
            case ONLINE_SPENDING_DEFINITION -> "온라인 소비액 개념";
            case OVERNIGHT_VISITOR_METHOD -> "숙박방문자수 집계 방법";
            case PER_CAPITA_DAILY_DATA -> "1인/1일 단위 데이터 수요";
            case POPULATION_ESTIMATE -> "모수 추정 개념";
            case RATIO_SUM_NOT_100 -> "비율값 합계 100% 미달/초과 사유";
            case SOCIAL_RAW_DATA -> "방한여행 트렌드 원문 데이터 요청";
            case SPENDING_INDUSTRY_CLASS -> "관광지출액 업종분류 문의";
            case STAY_DURATION_SCOPE -> "숙박/체류시간 데이터 대상 범위";
            case TOURISM_DEMAND_INDEX -> "관광수요지수 개념 문의";
            case UNLABELED -> "(미라벨·관광통계/실태조사)";
            case VISITOR_DEFINITION -> "현지인/외지인/외국인 개념";
            case VISITOR_SUM_RULE -> "방문자수 임의 합산 가능 여부";
        };
    }
}
