package kr.visitkorea.witheval.service;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.service.dto.CollectedAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class DatalabPlaywrightSession implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(DatalabPlaywrightSession.class);
    private static final String MAIN_PATH = "/datalab/portal/main/getMainForm.do";
    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    private static final Pattern ANALYZING_PATTERN = Pattern.compile("^분석\\s*중[.…\\.\\s]*$");
    /** 답변 스트리밍이 멈춘 뒤 추가로 확인할 폴링 횟수 (500ms 간격) */
    private static final int REPLY_STABLE_TICKS = 6;
    private static final long WAIT_LOG_EVERY_MS = 30_000;

    private final WithEvalProperties properties;
    private final Playwright playwright;
    private final Browser browser;
    private final BrowserContext context;
    private final Page page;
    private volatile boolean captureLoginDialogs = true;
    /** 동일 실행(run) 내 후속 질문에서 불필요한 메인 재진입·재로그인 방지 */
    private volatile boolean sessionLoggedIn = false;
    private volatile boolean aiChatReady = false;

    private DatalabPlaywrightSession(
            WithEvalProperties properties,
            Playwright playwright,
            Browser browser,
            BrowserContext context,
            Page page) {
        this.properties = properties;
        this.playwright = playwright;
        this.browser = browser;
        this.context = context;
        this.page = page;
    }

    static DatalabPlaywrightSession open(WithEvalProperties properties) {
        var pwConfig = properties.getPlaywright();
        Playwright playwright = Playwright.create();
        Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                .setHeadless(pwConfig.isHeadless())
                .setSlowMo(pwConfig.getSlowMoMs())
                .setArgs(List.of("--start-maximized")));
        BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1920, 1080)
                .setUserAgent(DESKTOP_USER_AGENT)
                .setLocale("ko-KR"));
        Page page = context.newPage();
        page.setDefaultTimeout(pwConfig.getTimeoutMs());
        return new DatalabPlaywrightSession(properties, playwright, browser, context, page);
    }

    boolean isHeaded() {
        return !properties.getPlaywright().isHeadless();
    }

    /** 사용자가 창을 닫았거나 컨텍스트가 종료된 경우 false */
    boolean isAlive() {
        try {
            return browser.isConnected() && !page.isClosed();
        } catch (Exception ex) {
            return false;
        }
    }

    boolean verifyLoginOnPc() {
        ensureLoggedIn();
        return isLoggedInOnPc();
    }

    CollectedAnswer ask(String question) {
        var pwConfig = properties.getPlaywright();
        long start = System.nanoTime();
        try {
            page.bringToFront();
            var selectors = properties.getDatalab().getSelectors();
            String chatInputSelector = selectors.getChatInput();
            ensureChatSessionReady(chatInputSelector);

            Locator input = page.locator(chatInputSelector).first();
            input.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
            input.click();
            input.fill("");
            input.fill(question);

            int messageCountBefore = page.locator("#chatList .chat-msg").count();
            page.locator(selectors.getChatSend()).first().click();
            waitForAssistantReply(messageCountBefore, pwConfig.getResponseWaitMs());

            String answer = enrichWithResultQueryData(extractLatestAssistantText());
            confirmChatReadyForNextTurn(chatInputSelector);
            pauseForObservation(pwConfig.getPauseAfterStepMs());

            long latencyMs = (System.nanoTime() - start) / 1_000_000;
            return new CollectedAnswer(answer, latencyMs, "playwright-headed:" + !properties.getPlaywright().isHeadless());
        } catch (Exception ex) {
            log.warn("Playwright step failed: {}", ex.getMessage());
            throw ex;
        }
    }

    private void ensureChatSessionReady(String chatInputSelector) {
        if (isChatInputVisible(chatInputSelector)) {
            aiChatReady = true;
            sessionLoggedIn = true;
            dismissPromotionalPopupsOnly();
            log.debug("Chat input visible — reuse session for next question");
            return;
        }
        if (aiChatReady) {
            tryRestoreChatPanel(chatInputSelector);
            if (isChatInputVisible(chatInputSelector)) {
                dismissPromotionalPopupsOnly();
                return;
            }
        }
        ensureLoggedIn();
        openAiChatFirstTime(chatInputSelector);
    }

    private void confirmChatReadyForNextTurn(String chatInputSelector) {
        if (isChatInputVisible(chatInputSelector)) {
            aiChatReady = true;
            return;
        }
        tryRestoreChatPanel(chatInputSelector);
        if (isChatInputVisible(chatInputSelector)) {
            aiChatReady = true;
            log.debug("Chat panel restored after reply for continuous questioning");
        } else {
            log.warn("Chat input not visible after reply; next step may reopen chat panel");
        }
    }

    private void ensureLoggedIn() {
        String chatInputSelector = properties.getDatalab().getSelectors().getChatInput();
        if (sessionLoggedIn && (isLoggedInOnPc() || isChatInputVisible(chatInputSelector))) {
            dismissPromotionalPopupsOnly();
            log.info("Data Lab session reuse: logged in or chat open (skip main navigation)");
            return;
        }
        sessionLoggedIn = false;
        aiChatReady = false;

        openMainPc();
        dismissPromotionalPopupsOnly();

        if (isLoggedInOnPc()) {
            sessionLoggedIn = true;
            log.info("Data Lab session already logged in (마이페이지·로그아웃 확인)");
            return;
        }

        var datalab = properties.getDatalab();
        var selectors = datalab.getSelectors();

        page.navigate(datalab.getBaseUrl() + datalab.getLoginPath());
        page.waitForLoadState(LoadState.DOMCONTENTLOADED);
        dismissPromotionalPopupsOnly();

        Locator idInput = page.locator(selectors.getLoginId()).first();
        Locator pwInput = page.locator(selectors.getLoginPw()).first();
        idInput.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        idInput.fill(properties.getAuth().getUsername());
        pwInput.fill(properties.getAuth().getPassword());

        AtomicReference<String> lastDialog = new AtomicReference<>();
        captureLoginDialogs = true;
        page.onDialog(dialog -> {
            if (captureLoginDialogs) {
                lastDialog.set(dialog.message());
                log.warn("Data Lab dialog: {}", dialog.message());
            }
            dialog.accept();
        });

        page.locator(selectors.getLoginSubmit()).first().click();

        long loginDeadline = System.currentTimeMillis() + properties.getPlaywright().getTimeoutMs();
        boolean landedOnMain = false;
        while (System.currentTimeMillis() < loginDeadline) {
            if (page.url().contains("getMainForm.do")) {
                landedOnMain = true;
                break;
            }
            page.waitForTimeout(300);
        }
        captureLoginDialogs = false;

        if (!landedOnMain) {
            openMainPc();
        } else {
            waitForMainStable();
        }
        dismissPromotionalPopupsOnly();
        waitForLoggedInMarkers();

        if (isLoggedInOnPc()) {
            sessionLoggedIn = true;
            log.info("Data Lab login succeeded (PC header: 마이페이지·로그아웃)");
            return;
        }

        String hint = lastDialog.get();
        String message = "데이터랩 로그인에 실패했습니다. PC 화면 우측 상단에 마이페이지·로그아웃이 보이는지 확인하세요.";
        if (hint != null && !hint.isBlank()) {
            message += " (" + hint + ")";
        }
        throw new IllegalStateException(message);
    }

    private void openMainPc() {
        page.navigate(properties.getDatalab().getBaseUrl() + MAIN_PATH);
        waitForMainStable();
    }

    private void waitForMainStable() {
        try {
            page.waitForLoadState(LoadState.DOMCONTENTLOADED);
            page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(15_000));
        } catch (PlaywrightException ex) {
            log.debug("main load wait: {}", ex.getMessage());
        }
    }

    private void waitForLoggedInMarkers() {
        try {
            page.getByRole(
                            com.microsoft.playwright.options.AriaRole.LINK,
                            new Page.GetByRoleOptions().setName("마이페이지"))
                    .first()
                    .waitFor(new Locator.WaitForOptions()
                            .setState(WaitForSelectorState.VISIBLE)
                            .setTimeout(properties.getPlaywright().getTimeoutMs()));
        } catch (PlaywrightException ex) {
            log.debug("wait for 마이페이지 link: {}", ex.getMessage());
        }
    }

    private boolean isLoggedInOnPc() {
        try {
            Locator myPageByRole = page.getByRole(
                    com.microsoft.playwright.options.AriaRole.LINK,
                    new Page.GetByRoleOptions().setName("마이페이지"));
            Locator logoutByRole = page.getByRole(
                    com.microsoft.playwright.options.AriaRole.LINK,
                    new Page.GetByRoleOptions().setName("로그아웃"));
            if (myPageByRole.count() > 0 && logoutByRole.count() > 0) {
                return myPageByRole.first().isVisible() && logoutByRole.first().isVisible();
            }
            var selectors = properties.getDatalab().getSelectors();
            Locator myPage = page.locator(selectors.getLoggedInMyPage()).first();
            Locator logout = page.locator(selectors.getLoggedInLogout()).first();
            return myPage.isVisible() && logout.isVisible();
        } catch (PlaywrightException ex) {
            log.debug("login marker check: {}", ex.getMessage());
            return false;
        }
    }

    private void openAiChatFirstTime(String chatInputSelector) {
        var selectors = properties.getDatalab().getSelectors();
        boolean chatOpen = isChatInputVisible(chatInputSelector);
        if (!isLoggedInOnPc() && !chatOpen) {
            sessionLoggedIn = false;
            aiChatReady = false;
            throw new IllegalStateException("로그인되지 않은 상태에서 AI 검색을 열 수 없습니다.");
        }
        dismissPromotionalPopupsOnly();

        if (isChatInputVisible(chatInputSelector)) {
            aiChatReady = true;
            sessionLoggedIn = true;
            return;
        }

        if (!page.url().contains("getMainForm.do")) {
            openMainPc();
            dismissPromotionalPopupsOnly();
        }
        Locator fab = page.locator(selectors.getAiSearchFab()).first();
        if (fab.count() > 0 && fab.isVisible()) {
            log.info("Opening AI chat via floating button (first time this run)");
            fab.click();
        } else {
            tryRestoreChatPanel(chatInputSelector);
        }

        page.locator(chatInputSelector)
                .first()
                .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        aiChatReady = true;
        sessionLoggedIn = true;
    }

    private void tryRestoreChatPanel(String chatInputSelector) {
        try {
            Locator wrap = page.locator(".chat-wrap");
            if (wrap.count() > 0) {
                wrap.first().evaluate("el => { el.style.display = 'block'; el.style.visibility = 'visible'; }");
            }
            Locator input = page.locator(chatInputSelector).first();
            if (input.count() > 0) {
                input.evaluate(
                        "el => { el.removeAttribute('disabled'); el.style.display = ''; }");
            }
        } catch (PlaywrightException ex) {
            log.debug("restore chat panel: {}", ex.getMessage());
        }
    }

    private boolean isChatInputVisible(String chatInputSelector) {
        try {
            Locator input = page.locator(chatInputSelector).first();
            return input.count() > 0 && input.isVisible();
        } catch (PlaywrightException ex) {
            return false;
        }
    }

    /** 공지·이벤트 팝업만 닫고, AI 채팅 패널은 유지한다. */
    private void dismissPromotionalPopupsOnly() {
        try {
            Locator todayClose = page.getByText("오늘하루 보지 않기");
            if (todayClose.count() > 0) {
                todayClose.first().click(new Locator.ClickOptions().setTimeout(2000));
            }
        } catch (PlaywrightException ignored) {
            // navigation mid-dismiss
        }
        try {
            Locator close = page.getByRole(
                    com.microsoft.playwright.options.AriaRole.BUTTON, new Page.GetByRoleOptions().setName("팝업창 닫기"));
            if (close.count() > 0) {
                close.first().click(new Locator.ClickOptions().setTimeout(1000));
            }
        } catch (PlaywrightException ignored) {
            // ignore
        }
    }

    private void pauseForObservation(long pauseMs) {
        if (pauseMs <= 0 || properties.getPlaywright().isHeadless()) {
            return;
        }
        page.waitForTimeout(pauseMs);
    }

    private void waitForAssistantReply(int messageCountBefore, long maxWaitMs) {
        long started = System.currentTimeMillis();
        long deadline = started + maxWaitMs;
        long lastLogAt = started;
        String lastSeen = "";
        int stableTicks = 0;

        log.info("Waiting for assistant reply (up to {} ms, skipping transient '분석 중…')", maxWaitMs);

        while (System.currentTimeMillis() < deadline) {
            int count = page.locator("#chatList .chat-msg").count();
            String current = readLastAssistantBubbleText();
            boolean newBubble = count > messageCountBefore;

            long now = System.currentTimeMillis();
            if (now - lastLogAt >= WAIT_LOG_EVERY_MS) {
                log.info(
                        "Still collecting reply… {}s elapsed, state={}",
                        (now - started) / 1000,
                        abbreviate(current));
                lastLogAt = now;
            }

            if (isCompleteAssistantReply(current) && (newBubble || !current.equals(lastSeen))) {
                if (current.equals(lastSeen)) {
                    stableTicks++;
                    if (stableTicks >= REPLY_STABLE_TICKS) {
                        log.info("Assistant reply collected after {} ms", now - started);
                        return;
                    }
                } else {
                    stableTicks = 1;
                    lastSeen = current;
                }
            } else {
                stableTicks = 0;
                if (current != null && !current.isBlank()) {
                    lastSeen = current;
                }
            }
            page.waitForTimeout(500);
        }
        log.warn(
                "Assistant reply wait timed out after {} ms; last seen: {}",
                maxWaitMs,
                abbreviate(lastSeen));
    }

    private String readLastAssistantBubbleText() {
        Locator lastAi = page.locator("#chatList .chat-msg.ai .chat-bubble").last();
        if (lastAi.count() == 0) {
            return "";
        }
        return lastAi.innerText().trim();
    }

    private String extractLatestAssistantText() {
        Locator bubble = findLatestCompleteAssistantBubble();
        if (bubble != null) {
            return bubble.innerText().trim();
        }
        String last = readLastAssistantBubbleText();
        if (!last.isBlank()) {
            return last;
        }
        Locator dialog = page.locator(".chat-wrap .chat-body");
        if (dialog.count() > 0) {
            return dialog.last().innerText().trim();
        }
        return "(응답 텍스트를 찾지 못했습니다. 셀렉터를 application.yml에서 조정하세요.)";
    }

    private Locator findLatestCompleteAssistantBubble() {
        Locator bubbles = page.locator("#chatList .chat-msg.ai .chat-bubble");
        int count = bubbles.count();
        for (int i = count - 1; i >= 0; i--) {
            Locator bubble = bubbles.nth(i);
            String text = bubble.innerText().trim();
            if (isCompleteAssistantReply(text)) {
                return bubble;
            }
        }
        if (count > 0) {
            return bubbles.last();
        }
        return null;
    }

    private String enrichWithResultQueryData(String baseAnswer) {
        Locator bubble = findLatestCompleteAssistantBubble();
        if (bubble == null) {
            return baseAnswer;
        }
        Locator resultBtn = locateResultQueryButton(bubble);
        if (resultBtn == null) {
            return baseAnswer;
        }
        log.info("Collecting inline data via '결과 조회' button in latest assistant message");
        try {
            clickAndWaitForResultData(resultBtn, bubble);
        } catch (PlaywrightException ex) {
            log.warn("Result query enrichment skipped: {}", ex.getMessage());
            return baseAnswer;
        }
        String payload = dedupePayload(scrapeResultPayload(bubble));
        if (payload.isBlank()) {
            return baseAnswer;
        }
        String normalizedBase = normalizeChunkKey(baseAnswer);
        String normalizedPayload = normalizeChunkKey(payload);
        if (normalizedBase.contains(normalizedPayload)) {
            return baseAnswer;
        }
        String marker = "--- 결과 조회 데이터 ---";
        if (baseAnswer.contains(marker)) {
            return baseAnswer;
        }
        return baseAnswer + "\n\n" + marker + "\n" + payload.trim();
    }

    private Locator locateResultQueryButton(Locator bubble) {
        String selector = properties.getDatalab().getSelectors().getResultQueryButton();
        Locator fromSelector = bubble.locator(selector).first();
        if (fromSelector.count() > 0 && fromSelector.isVisible()) {
            return fromSelector;
        }
        Locator byRole = bubble.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("결과 조회"));
        if (byRole.count() > 0 && byRole.first().isVisible()) {
            return byRole.first();
        }
        Locator byLink = bubble.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("결과 조회"));
        if (byLink.count() > 0 && byLink.first().isVisible()) {
            return byLink.first();
        }
        return null;
    }

    private void clickAndWaitForResultData(Locator resultBtn, Locator bubble) {
        try {
            page.waitForResponse(
                    response -> {
                        String url = response.url();
                        return url.contains("getExplSvcRst") || url.contains("/aip/");
                    },
                    () -> resultBtn.click(new Locator.ClickOptions().setTimeout(15_000)));
        } catch (PlaywrightException ex) {
            log.debug("Result query API wait skipped, using DOM polling: {}", ex.getMessage());
            if (resultBtn.isVisible()) {
                resultBtn.click(new Locator.ClickOptions().setTimeout(15_000));
            }
        }
        waitForResultQueryContent(bubble);
    }

    private void waitForResultQueryContent(Locator bubble) {
        long maxWaitMs = Math.min(properties.getPlaywright().getResponseWaitMs(), 180_000);
        long deadline = System.currentTimeMillis() + maxWaitMs;
        while (System.currentTimeMillis() < deadline) {
            if (!scrapeResultTables(bubble).isBlank()) {
                page.waitForTimeout(800);
                return;
            }
            if (!scrapeVisibleInsightLayer().isBlank()) {
                page.waitForTimeout(800);
                return;
            }
            page.waitForTimeout(400);
        }
        log.warn("Timed out waiting for result query table content");
    }

    private String scrapeResultPayload(Locator bubble) {
        String tables = scrapeResultTables(bubble);
        if (!tables.isBlank()) {
            return tables;
        }
        return scrapeVisibleInsightLayer();
    }

    private String scrapeResultTables(Locator bubble) {
        // .tblwrap 안의 table까지 함께 잡히지 않도록 한 단계만 수집
        String fromTblWrap = joinUniqueChunks(bubble.locator(".tblwrap"));
        if (!fromTblWrap.isBlank()) {
            return fromTblWrap;
        }
        String fromTableWrap = joinUniqueChunks(bubble.locator(".table-wrap"));
        if (!fromTableWrap.isBlank()) {
            return fromTableWrap;
        }
        return joinUniqueChunks(bubble.locator("table.table-type1"));
    }

    private String joinUniqueChunks(Locator regions) {
        LinkedHashSet<String> chunks = new LinkedHashSet<>();
        int count = regions.count();
        for (int i = 0; i < count; i++) {
            String chunk = regions.nth(i).innerText().trim();
            if (chunk.isBlank() || chunk.length() < 8) {
                continue;
            }
            chunks.add(chunk);
        }
        if (chunks.isEmpty()) {
            return "";
        }
        return String.join("\n\n", chunks);
    }

    private static String dedupePayload(String payload) {
        if (payload == null || payload.isBlank()) {
            return "";
        }
        String[] parts = payload.split("\\n\\n+");
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isBlank()) {
                continue;
            }
            String key = normalizeChunkKey(trimmed);
            if (!seen.add(key)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append(trimmed);
        }
        return sb.toString().trim();
    }

    private static String normalizeChunkKey(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private String scrapeVisibleInsightLayer() {
        Locator layers = page.locator(".insight-layer");
        for (int i = 0; i < layers.count(); i++) {
            Locator layer = layers.nth(i);
            try {
                if (layer.isVisible()) {
                    String text = layer.innerText().trim();
                    if (text.length() > 15) {
                        return text;
                    }
                }
            } catch (PlaywrightException ignored) {
                // stale element while chat updates
            }
        }
        return "";
    }

    private static boolean isCompleteAssistantReply(String text) {
        return text != null && !text.isBlank() && !isWelcomeAssistantText(text) && !isTransitionalAssistantText(text);
    }

    private static boolean isWelcomeAssistantText(String text) {
        return text != null && text.strip().startsWith("안녕하세요 데이터랩 AI입니다");
    }

    private static boolean isTransitionalAssistantText(String text) {
        if (text == null || text.isBlank()) {
            return true;
        }
        String normalized = text.strip().replaceAll("\\s+", " ");
        if (ANALYZING_PATTERN.matcher(normalized).matches()) {
            return true;
        }
        if (normalized.length() <= 24 && normalized.contains("분석") && normalized.contains("중")) {
            return true;
        }
        return false;
    }

    private static String abbreviate(String text) {
        if (text == null || text.isBlank()) {
            return "(empty)";
        }
        return text.length() <= 80 ? text : text.substring(0, 80) + "…";
    }

    @Override
    public void close() {
        try {
            context.close();
        } catch (Exception ignored) {
            // ignore
        }
        try {
            browser.close();
        } catch (Exception ignored) {
            // ignore
        }
        try {
            playwright.close();
        } catch (Exception ignored) {
            // ignore
        }
    }
}