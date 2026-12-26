package kr.visitkorea.witheval.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "witheval")
public class WithEvalProperties {

    private final Datalab datalab = new Datalab();
    private final Auth auth = new Auth();
    private final Playwright playwright = new Playwright();
    private final OpenAi openai = new OpenAi();
    private final Evaluation evaluation = new Evaluation();

    public Datalab getDatalab() {
        return datalab;
    }

    public Auth getAuth() {
        return auth;
    }

    public Playwright getPlaywright() {
        return playwright;
    }

    public OpenAi getOpenai() {
        return openai;
    }

    public Evaluation getEvaluation() {
        return evaluation;
    }

    public static class Datalab {
        private String baseUrl = "https://datalab.visitkorea.or.kr";
        private String loginPath = "/datalab/portal/mbr/getMbrLoginForm.do";
        private final Selectors selectors = new Selectors();

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getLoginPath() {
            return loginPath;
        }

        public void setLoginPath(String loginPath) {
            this.loginPath = loginPath;
        }

        public Selectors getSelectors() {
            return selectors;
        }
    }

    public static class Selectors {
        private String aiSearchFab = "text=AI 검색";
        private String chatInput = "textarea";
        private String chatSend = "button:has-text('보내기')";
        private String loginId = "input[type='text']";
        private String loginPw = "input[type='password']";
        private String loginSubmit = "button:has-text('로그인')";
        private String loggedInMyPage = "a:has-text('마이페이지')";
        private String loggedInLogout = "a:has-text('로그아웃')";
        private String resultQueryButton = "[data-run], button:has-text('결과 조회')";

        public String getAiSearchFab() {
            return aiSearchFab;
        }

        public void setAiSearchFab(String aiSearchFab) {
            this.aiSearchFab = aiSearchFab;
        }

        public String getChatInput() {
            return chatInput;
        }

        public void setChatInput(String chatInput) {
            this.chatInput = chatInput;
        }

        public String getChatSend() {
            return chatSend;
        }

        public void setChatSend(String chatSend) {
            this.chatSend = chatSend;
        }

        public String getLoginId() {
            return loginId;
        }

        public void setLoginId(String loginId) {
            this.loginId = loginId;
        }

        public String getLoginPw() {
            return loginPw;
        }

        public void setLoginPw(String loginPw) {
            this.loginPw = loginPw;
        }

        public String getLoginSubmit() {
            return loginSubmit;
        }

        public void setLoginSubmit(String loginSubmit) {
            this.loginSubmit = loginSubmit;
        }

        public String getLoggedInMyPage() {
            return loggedInMyPage;
        }

        public void setLoggedInMyPage(String loggedInMyPage) {
            this.loggedInMyPage = loggedInMyPage;
        }

        public String getLoggedInLogout() {
            return loggedInLogout;
        }

        public void setLoggedInLogout(String loggedInLogout) {
            this.loggedInLogout = loggedInLogout;
        }

        public String getResultQueryButton() {
            return resultQueryButton;
        }

        public void setResultQueryButton(String resultQueryButton) {
            this.resultQueryButton = resultQueryButton;
        }
    }

    public static class Auth {
        private String username = "";
        private String password = "";

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public boolean isConfigured() {
            return username != null && !username.isBlank() && password != null && !password.isBlank();
        }
    }

    public static class Playwright {
        private boolean headless = false;
        private long slowMoMs = 0;
        private long pauseAfterStepMs = 2500;
        private long timeoutMs = 120_000;
        private long responseWaitMs = 600_000;
        /** 결과 조회 버튼 클릭·표 로딩 최대 대기 (0이면 스킵) */
        private long resultQueryMaxWaitMs = 5_000;
        private long resultQueryClickTimeoutMs = 4_000;
        private boolean enrichResultQuery = true;

        public boolean isHeadless() {
            return headless;
        }

        public void setHeadless(boolean headless) {
            this.headless = headless;
        }

        public long getSlowMoMs() {
            return slowMoMs;
        }

        public void setSlowMoMs(long slowMoMs) {
            this.slowMoMs = slowMoMs;
        }

        public long getPauseAfterStepMs() {
            return pauseAfterStepMs;
        }

        public void setPauseAfterStepMs(long pauseAfterStepMs) {
            this.pauseAfterStepMs = pauseAfterStepMs;
        }

        public long getTimeoutMs() {
            return timeoutMs;
        }

        public void setTimeoutMs(long timeoutMs) {
            this.timeoutMs = timeoutMs;
        }

        public long getResponseWaitMs() {
            return responseWaitMs;
        }

        public void setResponseWaitMs(long responseWaitMs) {
            this.responseWaitMs = responseWaitMs;
        }

        public long getResultQueryMaxWaitMs() {
            return resultQueryMaxWaitMs;
        }

        public void setResultQueryMaxWaitMs(long resultQueryMaxWaitMs) {
            this.resultQueryMaxWaitMs = resultQueryMaxWaitMs;
        }

        public long getResultQueryClickTimeoutMs() {
            return resultQueryClickTimeoutMs;
        }

        public void setResultQueryClickTimeoutMs(long resultQueryClickTimeoutMs) {
            this.resultQueryClickTimeoutMs = resultQueryClickTimeoutMs;
        }

        public boolean isEnrichResultQuery() {
            return enrichResultQuery;
        }

        public void setEnrichResultQuery(boolean enrichResultQuery) {
            this.enrichResultQuery = enrichResultQuery;
        }
    }

    public static class OpenAi {
        private String apiKey = "";
        private String model = "gpt-4o-mini";
        private String baseUrl = "https://api.openai.com/v1";

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public static class Evaluation {
        private long speedSlaMs = 15_000;
        /** false면 Judge 차원·규칙만으로 의도 충족 판정 (별도 LLM 호출 없음) */
        private boolean intentFulfillmentUseLlm = false;
        private List<Dimension> dimensions = new ArrayList<>();

        public long getSpeedSlaMs() {
            return speedSlaMs;
        }

        public void setSpeedSlaMs(long speedSlaMs) {
            this.speedSlaMs = speedSlaMs;
        }

        public boolean isIntentFulfillmentUseLlm() {
            return intentFulfillmentUseLlm;
        }

        public void setIntentFulfillmentUseLlm(boolean intentFulfillmentUseLlm) {
            this.intentFulfillmentUseLlm = intentFulfillmentUseLlm;
        }

        public List<Dimension> getDimensions() {
            return dimensions;
        }

        public void setDimensions(List<Dimension> dimensions) {
            this.dimensions = dimensions;
        }
    }

    public static class Dimension {
        private String code;
        private String name;
        private boolean automated = true;

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public boolean isAutomated() {
            return automated;
        }

        public void setAutomated(boolean automated) {
            this.automated = automated;
        }
    }
}