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
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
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
    private static final int REPLY_STABLE_TICKS = 3;
    private static final int REPLY_POLL_MS = 200;
    private static final long WAIT_LOG_EVERY_MS = 30_000;
    /** 피드백 UI 조작만 짧은 타임아웃 (다음 질문 대기 방지) */
    private static final int FEEDBACK_ACTION_TIMEOUT_MS = 3_000;
    private static final int FEEDBACK_FIND_MAX_MS = 2_500;
    private static final int FEEDBACK_FIND_PRIMED_MS = 600;
    private static final int FEEDBACK_SEND_ACK_MS = 900;
    private static final int FEEDBACK_UI_POLL_MS = 50;
    private static final int FEEDBACK_SEND_READY_GRACE_MS = 1_000;
    private static final int FEEDBACK_CHAT_READY_MS = 1_500;

    private final WithEvalProperties properties;
    private final Playwright playwright;
    private final Browser browser;
    private final BrowserContext context;
    private final Page page;
    private volatile boolean captureLoginDialogs = true;
    /** 동일 실행(run) 내 후속 질문에서 불필요한 메인 재진입·재로그인 방지 */
    private volatile boolean sessionLoggedIn = false;
    private volatile boolean aiChatReady = false;
    /** run당 한 번: 새 채팅 생성 후 대화명을 테스트_YYMMDDHHmm로 설정 */
    private volatile boolean evaluationChatPrepared = false;
    /** 직전 답변 말풍선에 피드백 「보내기」가 보였는지 (Judge 병렬 대기·즉시 전송용) */
    private volatile boolean feedbackSendButtonOnLastReply = false;
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter CHAT_TITLE_DATE_TIME = DateTimeFormatter.ofPattern("yyMMddHHmm");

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

    /** 통합 스모크 테스트에서 DOM 진단용 */
    Page pageForDiagnostics() {
        return page;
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
        feedbackSendButtonOnLastReply = false;
        try {
            page.bringToFront();
            var selectors = properties.getDatalab().getSelectors();
            String chatInputSelector = selectors.getChatInput();
            ensureChatSessionReady(chatInputSelector);
            prepareEvaluationChatWorkspace(chatInputSelector);

            int messageCountBefore = page.locator("#chatList .chat-msg").count();
            sendChatQuestion(question, chatInputSelector, selectors.getChatSend());
            waitForAssistantReply(messageCountBefore, pwConfig.getResponseWaitMs());

            String baseAnswer = extractLatestAssistantText();
            snapFeedbackSendVisibilityAfterReply();
            confirmChatReadyForNextTurn(chatInputSelector);
            String answer = enrichAnswerAfterReply(baseAnswer);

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

    /**
     * 평가 run의 첫 질문 전에 새 채팅을 열고 좌측 목록 대화명을 {@code 테스트_yyMMddHHmm}로 바꿉니다.
     */
    private void prepareEvaluationChatWorkspace(String chatInputSelector) {
        if (evaluationChatPrepared) {
            return;
        }
        Locator chatWrap = page.locator(".chat-wrap").first();
        ensureChatSidebarOpen(chatWrap);

        Locator newChatBtn = chatWrap.locator("button.btn-chat-new");
        newChatBtn.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        log.info("Opening fresh chat for evaluation (새 채팅)");
        newChatBtn.click();

        Locator newRoom = chatWrap.locator("#chatRooms .history-item")
                .filter(new Locator.FilterOptions().setHasText("새 대화"))
                .last();
        newRoom.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE)
                .setTimeout(properties.getPlaywright().getTimeoutMs()));

        Locator editBtn = newRoom.locator("button.btn-edit");
        editBtn.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        editBtn.click();

        Locator modal = page.locator("#chatRename.modal-chat-edit");
        modal.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        String title = evaluationChatTitle(ZonedDateTime.now(KOREA));
        Locator nameInput = page.locator("#convsNm");
        nameInput.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        nameInput.fill("");
        nameInput.fill(title);

        modal.locator("button.btn-primary")
                .filter(new Locator.FilterOptions().setHasText("확인"))
                .first()
                .click();

        modal.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.HIDDEN)
                .setTimeout(properties.getPlaywright().getTimeoutMs()));

        chatWrap.locator("#chatRooms .history-item")
                .filter(new Locator.FilterOptions().setHasText(title))
                .first()
                .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        page.locator(chatInputSelector)
                .first()
                .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        evaluationChatPrepared = true;
        log.info("Evaluation chat ready with title '{}'", title);
        pauseForObservation(properties.getPlaywright().getPauseAfterStepMs());
    }

    private void ensureChatSidebarOpen(Locator chatWrap) {
        try {
            if (!chatWrap.isVisible()) {
                return;
            }
            String state = chatWrap.getAttribute("data-chatsidebar");
            if ("closed".equalsIgnoreCase(state)) {
                log.info("Opening chat sidebar (대화 목록)");
                chatWrap.locator("button.btn-chat-sidebar").first().click();
                page.waitForTimeout(400);
            }
        } catch (PlaywrightException ex) {
            log.debug("chat sidebar open: {}", ex.getMessage());
        }
    }

    static String evaluationChatTitle(ZonedDateTime when) {
        return "테스트_" + when.format(CHAT_TITLE_DATE_TIME);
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

    /** 피드백 직후에는 isVisible()이 false여도 DOM에 입력창이 있으면 다음 질문을 보낼 수 있습니다. */
    private boolean isMainChatInputUsable(String chatInputSelector) {
        if (isChatInputVisible(chatInputSelector)) {
            return true;
        }
        try {
            Object usable = page.evaluate(
                    """
                    () => {
                      const input = document.querySelector('#chatSendText, input.chat-send-text');
                      if (!input || input.disabled) return false;
                      const foot = input.closest('.chat-foot, .chat-wrap');
                      if (!foot) return true;
                      const r = input.getBoundingClientRect();
                      return r.width > 0 && r.height > 0;
                    }
                    """);
            return Boolean.TRUE.equals(usable);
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

    /**
     * Judge 대기와 병렬로 「보내기」 버튼이 나타날 때까지 대기합니다(클릭 없음).
     *
     * @return 보내기 버튼을 확인했으면 true
     */
    boolean ensureFeedbackSendButtonVisible(AtomicBoolean judgingActive) {
        page.bringToFront();
        scrollChatTranscriptToBottom();
        if (feedbackSendButtonOnLastReply && isFeedbackSendButtonVisibleOnLastAi()) {
            return true;
        }
        while (judgingActive == null || judgingActive.get()) {
            scrollChatTranscriptToBottom();
            if (isFeedbackSendButtonVisibleOnLastAi()) {
                feedbackSendButtonOnLastReply = true;
                log.debug("Feedback send button visible on latest AI reply");
                return true;
            }
            page.waitForTimeout(FEEDBACK_UI_POLL_MS);
        }
        long graceDeadline = System.currentTimeMillis() + FEEDBACK_SEND_READY_GRACE_MS;
        while (System.currentTimeMillis() < graceDeadline) {
            if (isFeedbackSendButtonVisibleOnLastAi()) {
                feedbackSendButtonOnLastReply = true;
                return true;
            }
            page.waitForTimeout(FEEDBACK_UI_POLL_MS);
        }
        boolean visible = isFeedbackSendButtonVisibleOnLastAi();
        feedbackSendButtonOnLastReply = visible;
        return visible;
    }

    boolean submitNegativeFeedback(String feedbackText, boolean sendButtonPrimed) {
        return submitChatFeedback(DatalabChatFeedbackPolarity.NEGATIVE, feedbackText, sendButtonPrimed);
    }

    boolean submitNegativeFeedback(String feedbackText) {
        return submitNegativeFeedback(feedbackText, false);
    }

    boolean submitPositiveFeedback(String feedbackText, boolean sendButtonPrimed) {
        return submitChatFeedback(DatalabChatFeedbackPolarity.POSITIVE, feedbackText, sendButtonPrimed);
    }

    /** @return 데이터랩 UI 전송 성공 여부 */
    boolean submitChatFeedback(DatalabChatFeedbackPolarity polarity, String feedbackText, boolean sendButtonPrimed) {
        if (polarity == null || feedbackText == null || feedbackText.isBlank()) {
            return false;
        }
        String chatInputSelector = properties.getDatalab().getSelectors().getChatInput();
        boolean sent = false;
        try {
            page.bringToFront();
            dismissPromotionalPopupsOnly();
            scrollChatTranscriptToBottom();

            Locator lastAi = latestAssistantMessageWithFeedback();
            lastAi.scrollIntoViewIfNeeded();
            Locator feedback = findFeedbackBlock(lastAi, sendButtonPrimed || feedbackSendButtonOnLastReply);
            if (feedback == null) {
                log.warn("답변 피드백 UI(.fb)를 찾지 못해 건너뜁니다.");
                return false;
            }

            int maxLen = feedbackInputMaxLength(locateFeedbackInput(feedback));
            String clipped = DatalabChatFeedbackComposer.clip(feedbackText, maxLen);
            boolean sendPrimed = sendButtonPrimed || feedbackSendButtonOnLastReply;

            sent = submitFeedbackWithPlaywright(polarity, feedback, clipped, sendPrimed);
            if (!sent) {
                log.warn("Playwright feedback path failed; retrying via DOM script");
                sent = submitFeedbackViaDom(polarity, clipped);
            }
            if (sent) {
                log.info(
                        "Submitted datalab chat {} feedback ({} chars)",
                        polarity == DatalabChatFeedbackPolarity.POSITIVE ? "positive" : "negative",
                        clipped.length());
            } else {
                log.warn("답변 피드백 전송을 확인하지 못했습니다. 다음 질문을 계속 시도합니다.");
            }
        } catch (Exception ex) {
            log.warn("답변 피드백 처리 실패(평가는 계속): {}", ex.getMessage());
            sent = false;
        } finally {
            feedbackSendButtonOnLastReply = false;
            ensureChatReadyAfterFeedback(chatInputSelector);
        }
        return sent;
    }

    private void snapFeedbackSendVisibilityAfterReply() {
        scrollChatTranscriptToBottom();
        feedbackSendButtonOnLastReply = isFeedbackSendButtonVisibleOnLastAi();
    }

    private boolean isFeedbackSendButtonVisibleOnLastAi() {
        try {
            Locator lastAi = latestAssistantMessageWithFeedback();
            if (lastAi.count() == 0) {
                return false;
            }
            Locator fb = lastAi.locator(".fb, .chat-feedback").first();
            if (fb.count() == 0 || !fb.isVisible()) {
                return false;
            }
            Locator send = locateFeedbackSendButton(fb);
            return send.count() > 0 && send.isVisible();
        } catch (PlaywrightException ex) {
            return false;
        }
    }

    private boolean submitFeedbackWithPlaywright(
            DatalabChatFeedbackPolarity polarity, Locator feedback, String clipped, boolean sendPrimed) {
        try {
            feedback.scrollIntoViewIfNeeded();
            feedback.evaluate("el => el.scrollIntoView({ block: 'center', inline: 'nearest' })");

            Locator ratingBtn =
                    polarity == DatalabChatFeedbackPolarity.POSITIVE
                            ? locateLikeButton(feedback)
                            : locateDislikeButton(feedback);
            if (ratingBtn.count() > 0) {
                ratingBtn.click(new Locator.ClickOptions().setForce(true).setTimeout(FEEDBACK_ACTION_TIMEOUT_MS));
            }
            page.waitForTimeout(sendPrimed ? 40 : 100);

            Locator input = locateFeedbackInput(feedback);
            input.waitFor(feedbackWaitVisible());
            input.fill(clipped, new Locator.FillOptions().setTimeout(FEEDBACK_ACTION_TIMEOUT_MS));

            Locator sendBtn = locateFeedbackSendButton(feedback);
            sendBtn.waitFor(feedbackWaitVisible());
            clickFeedbackSendAndWait(sendBtn, input, clipped);
            waitForFeedbackAcknowledgement();
            return feedbackSendAcknowledged();
        } catch (PlaywrightException ex) {
            log.warn("Playwright feedback interaction failed: {}", ex.getMessage());
            return false;
        }
    }

    private Locator latestAssistantMessageLocator() {
        return page.locator("#chatList .chat-msg.ai").last();
    }

    /** 환영 말풍선이 아닌, 피드백(.fb)이 붙은 최신 AI 답변 */
    private Locator latestAssistantMessageWithFeedback() {
        Locator ais = page.locator("#chatList .chat-msg.ai");
        int count = ais.count();
        for (int i = count - 1; i >= 0; i--) {
            Locator ai = ais.nth(i);
            Locator fb = ai.locator(".fb, .chat-feedback").first();
            if (fb.count() > 0) {
                return ai;
            }
        }
        return latestAssistantMessageLocator();
    }

    private boolean feedbackSendAcknowledged() {
        try {
            Locator ai = latestAssistantMessageWithFeedback();
            Locator fb = ai.locator(".fb, .chat-feedback").first();
            if (fb.count() == 0) {
                return true;
            }
            Locator input = locateFeedbackInput(fb);
            if (input.count() == 0 || !input.isVisible()) {
                return true;
            }
            String value = input.inputValue();
            if (value == null || value.isBlank()) {
                return true;
            }
            Locator msg = fb.locator(".fbmsg").first();
            if (msg.count() > 0 && !msg.innerText().isBlank()) {
                return true;
            }
            return false;
        } catch (PlaywrightException ex) {
            return true;
        }
    }

    private boolean submitFeedbackViaDom(DatalabChatFeedbackPolarity polarity, String clipped) {
        Object raw = page.evaluate(
                """
                (args) => {
                  const text = args.text;
                  const positive = args.positive === true;
                  const aiMsgs = document.querySelectorAll('#chatList .chat-msg.ai');
                  if (!aiMsgs.length) return { ok: false, error: 'no-ai-msg' };
                  let last = null;
                  for (let i = aiMsgs.length - 1; i >= 0; i--) {
                    if (aiMsgs[i].querySelector('.fb, .chat-feedback')) {
                      last = aiMsgs[i];
                      break;
                    }
                  }
                  if (!last) last = aiMsgs[aiMsgs.length - 1];
                  let fb =
                    last.querySelector('.fb') ||
                    last.querySelector('.chat-feedback') ||
                    last.querySelector('.chat-bubble .fb');
                  if (!fb) {
                    const bubbles = last.querySelectorAll('.fb, .chat-feedback');
                    fb = bubbles.length ? bubbles[bubbles.length - 1] : null;
                  }
                  if (!fb) return { ok: false, error: 'no-feedback-block' };
                  fb.scrollIntoView({ block: 'center' });
                  let ratingBtn = null;
                  if (positive) {
                    ratingBtn =
                      fb.querySelector('.btn-feedback-like') ||
                      fb.querySelector('button[data-r="1"]') ||
                      Array.from(fb.querySelectorAll('button')).find(
                        (b) => (b.getAttribute('aria-label') || '') === '좋아요'
                      );
                  } else {
                    ratingBtn =
                      fb.querySelector('.btn-feedback-dislike') ||
                      fb.querySelector('button[data-r="-1"]') ||
                      Array.from(fb.querySelectorAll('button')).find(
                        (b) => (b.getAttribute('aria-label') || '') === '아쉬워요'
                      );
                  }
                  if (ratingBtn) ratingBtn.click();
                  const input =
                    fb.querySelector('input.chat-feedback-text') ||
                    fb.querySelector('input[placeholder*="피드백"]') ||
                    fb.querySelector('input[aria-label*="피드백"]') ||
                    fb.querySelector('.fb input') ||
                    fb.querySelector('input:not([type="button"])');
                  if (!input) return { ok: false, error: 'no-feedback-input' };
                  input.focus();
                  input.value = text;
                  input.dispatchEvent(new Event('input', { bubbles: true }));
                  input.dispatchEvent(new Event('change', { bubbles: true }));
                  let send =
                    fb.querySelector('.btn-feedback-send') ||
                    fb.querySelector('button[data-send="1"]');
                  if (!send) {
                    send = Array.from(fb.querySelectorAll('button')).find(
                      (b) => (b.textContent || '').trim() === '보내기'
                    );
                  }
                  if (!send) return { ok: false, error: 'no-send-button' };
                  send.click();
                  return { ok: true, valueAfter: input.value };
                }
                """,
                java.util.Map.of(
                        "text",
                        clipped,
                        "positive",
                        polarity == DatalabChatFeedbackPolarity.POSITIVE));
        if (!(raw instanceof java.util.Map<?, ?> map)) {
            return false;
        }
        Object ok = map.get("ok");
        if (!Boolean.TRUE.equals(ok)) {
            log.warn("DOM feedback script failed: {}", map.get("error"));
            return false;
        }
        page.waitForTimeout(80);
        scrollChatTranscriptToBottom();
        scrollChatFootIntoView(properties.getDatalab().getSelectors().getChatInput());
        return true;
    }

    private void scrollChatTranscriptToBottom() {
        try {
            Locator body = page.locator(".chat-main .chat-body, .chat-wrap .chat-body").first();
            if (body.count() > 0) {
                body.evaluate("el => { el.scrollTop = el.scrollHeight; }");
            }
        } catch (PlaywrightException ex) {
            log.debug("chat-body scroll: {}", ex.getMessage());
        }
    }

    private void scrollChatFootIntoView(String chatInputSelector) {
        scrollChatTranscriptToBottom();
        try {
            page.evaluate(
                    """
                    () => {
                      const wrap = document.querySelector('.chat-wrap, .chat-main');
                      const body = document.querySelector('.chat-main .chat-body, .chat-wrap .chat-body');
                      const foot = document.querySelector('.chat-foot, .chat-foot-input');
                      if (body) body.scrollTop = body.scrollHeight;
                      if (wrap && wrap.scrollHeight > wrap.clientHeight) {
                        wrap.scrollTop = wrap.scrollHeight;
                      }
                      if (foot) foot.scrollIntoView({ block: 'end', inline: 'nearest' });
                      const input = document.querySelector('#chatSendText, input.chat-send-text');
                      if (input) input.scrollIntoView({ block: 'end', inline: 'nearest' });
                    }
                    """);
            Locator foot = page.locator(".chat-foot, .chat-foot-input").first();
            if (foot.count() > 0) {
                foot.scrollIntoViewIfNeeded();
            }
            Locator input = page.locator(chatInputSelector).first();
            if (input.count() > 0) {
                input.evaluate("el => el.scrollIntoView({ block: 'end', inline: 'nearest' })");
            }
        } catch (PlaywrightException ex) {
            log.debug("chat-foot scroll: {}", ex.getMessage());
        }
    }

    /** 뷰포트 밖 입력창도 DOM/force로 질문을 보냅니다. */
    private void sendChatQuestion(String question, String chatInputSelector, String chatSendSelector) {
        scrollChatFootIntoView(chatInputSelector);
        dismissPromotionalPopupsOnly();
        Locator input = page.locator(chatInputSelector).first();
        input.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.ATTACHED)
                .setTimeout(properties.getPlaywright().getTimeoutMs()));
        try {
            input.click(new Locator.ClickOptions().setForce(true).setTimeout(3_000));
            input.fill("");
            input.fill(question, new Locator.FillOptions().setTimeout(5_000));
            page.locator(chatSendSelector).first().click(new Locator.ClickOptions().setForce(true));
            return;
        } catch (PlaywrightException ex) {
            log.debug("Playwright chat send failed ({}), using DOM", ex.getMessage());
        }
        boolean sent = sendChatQuestionViaDom(question, chatSendSelector);
        if (!sent) {
            throw new PlaywrightException("Main chat question could not be sent after feedback/UI scroll");
        }
    }

    private boolean sendChatQuestionViaDom(String question, String chatSendSelector) {
        Object raw = page.evaluate(
                """
                (args) => {
                  const text = args.text;
                  const sendSel = args.sendSel;
                  const input =
                    document.querySelector('#chatSendText') ||
                    document.querySelector('input.chat-send-text');
                  if (!input) return { ok: false, error: 'no-chat-input' };
                  input.removeAttribute('disabled');
                  input.focus();
                  input.value = text;
                  input.dispatchEvent(new Event('input', { bubbles: true }));
                  input.dispatchEvent(new Event('change', { bubbles: true }));
                  const trySel = (sel) => {
                    try { return document.querySelector(sel); } catch (e) { return null; }
                  };
                  const parts = (sendSel || '').split(',').map((s) => s.trim()).filter(Boolean);
                  let sendBtn = null;
                  for (const p of parts) {
                    sendBtn = trySel(p);
                    if (sendBtn) break;
                  }
                  if (!sendBtn) {
                    sendBtn =
                      document.querySelector('button.btn-chat-send') ||
                      document.querySelector('.btn-chat-send');
                  }
                  if (!sendBtn) return { ok: false, error: 'no-send-btn' };
                  sendBtn.click();
                  return { ok: true };
                }
                """,
                java.util.Map.of("text", question, "sendSel", chatSendSelector));
        if (!(raw instanceof java.util.Map<?, ?> map) || !Boolean.TRUE.equals(map.get("ok"))) {
            log.warn("DOM chat send failed: {}", raw);
            return false;
        }
        return true;
    }

    private Locator findFeedbackBlock(Locator lastAiMessage, boolean sendPrimed) {
        long budgetMs = sendPrimed ? FEEDBACK_FIND_PRIMED_MS : FEEDBACK_FIND_MAX_MS;
        long deadline = System.currentTimeMillis() + budgetMs;
        while (System.currentTimeMillis() < deadline) {
            Locator onMessage = lastAiMessage.locator(".fb, .chat-feedback").first();
            if (onMessage.count() > 0 && onMessage.isVisible()) {
                return onMessage;
            }
            Locator lastOnList = page.locator("#chatList .chat-msg.ai .fb, #chatList .chat-msg.ai .chat-feedback")
                    .last();
            if (lastOnList.count() > 0 && lastOnList.isVisible()) {
                return lastOnList;
            }
            page.waitForTimeout(FEEDBACK_UI_POLL_MS);
        }
        return null;
    }

    private void ensureChatReadyAfterFeedback(String chatInputSelector) {
        dismissPromotionalPopupsOnly();
        try {
            page.keyboard().press("Escape");
        } catch (PlaywrightException ignored) {
            // ignore
        }
        tryRestoreChatPanel(chatInputSelector);
        long deadline = System.currentTimeMillis() + FEEDBACK_CHAT_READY_MS;
        while (System.currentTimeMillis() < deadline) {
            scrollChatFootIntoView(chatInputSelector);
            if (isMainChatInputUsable(chatInputSelector)) {
                try {
                    page.evaluate(
                            """
                            () => {
                              const input = document.querySelector('#chatSendText, input.chat-send-text');
                              if (input) {
                                input.removeAttribute('disabled');
                                input.focus();
                              }
                            }
                            """);
                    aiChatReady = true;
                    log.debug("Main chat input ready after feedback");
                    return;
                } catch (PlaywrightException ex) {
                    log.debug("chat input focus after feedback: {}", ex.getMessage());
                }
            }
            tryRestoreChatPanel(chatInputSelector);
            page.waitForTimeout(FEEDBACK_UI_POLL_MS);
        }
        log.warn("Main chat input not confirmed after feedback; next ask() will try to restore");
    }

    private Locator.WaitForOptions feedbackWaitVisible() {
        return new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE)
                .setTimeout(FEEDBACK_ACTION_TIMEOUT_MS);
    }

    private static Locator locateDislikeButton(Locator feedback) {
        Locator legacy = feedback.locator(".btn-feedback-dislike").first();
        if (legacy.count() > 0) {
            return legacy;
        }
        Locator dataRating = feedback.locator("button[data-r='-1']").first();
        if (dataRating.count() > 0) {
            return dataRating;
        }
        return feedback.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("아쉬워요")).first();
    }

    private static Locator locateLikeButton(Locator feedback) {
        Locator legacy = feedback.locator(".btn-feedback-like").first();
        if (legacy.count() > 0) {
            return legacy;
        }
        Locator dataRating = feedback.locator("button[data-r='1']").first();
        if (dataRating.count() > 0) {
            return dataRating;
        }
        return feedback.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("좋아요")).first();
    }

    private static Locator locateFeedbackSendButton(Locator feedback) {
        Locator legacy = feedback.locator(".btn-feedback-send").first();
        if (legacy.count() > 0) {
            return legacy;
        }
        Locator dataSend = feedback.locator("button[data-send='1']").first();
        if (dataSend.count() > 0) {
            return dataSend;
        }
        return feedback.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("보내기")).first();
    }

    private Locator locateFeedbackInput(Locator feedback) {
        Locator byClass = feedback.locator("input.chat-feedback-text").first();
        if (byClass.count() > 0) {
            return byClass;
        }
        Locator byPlaceholder = feedback.getByPlaceholder("답변 피드백");
        if (byPlaceholder.count() > 0) {
            return byPlaceholder.first();
        }
        Locator generic = feedback.locator("input:not([type='button']):not([type='submit'])").first();
        if (generic.count() > 0) {
            return generic;
        }
        return feedback.locator("input").first();
    }

    private void clickFeedbackSendAndWait(Locator sendBtn, Locator input, String expectedText) {
        sendBtn.scrollIntoViewIfNeeded();
        try {
            page.waitForResponse(
                    response -> isFeedbackSubmitResponse(response.url()),
                    new Page.WaitForResponseOptions().setTimeout(FEEDBACK_ACTION_TIMEOUT_MS),
                    () -> sendBtn.click(new Locator.ClickOptions()
                            .setForce(true)
                            .setTimeout(FEEDBACK_ACTION_TIMEOUT_MS)));
        } catch (PlaywrightException ex) {
            log.debug("Feedback API wait skipped, using force click: {}", ex.getMessage());
            sendBtn.click(new Locator.ClickOptions().setForce(true).setTimeout(FEEDBACK_ACTION_TIMEOUT_MS));
        }
        if (!waitForFeedbackInputCleared(input, expectedText)) {
            try {
                input.press("Enter");
            } catch (PlaywrightException ignored) {
                // input may be gone after send
            }
        }
    }

    private static boolean isFeedbackSubmitResponse(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String lower = url.toLowerCase();
        return lower.contains("feedback")
                || lower.contains("fbck")
                || lower.contains("savefb")
                || lower.contains("ansrfbk")
                || lower.contains("ansrfback")
                || lower.contains("convsfbck")
                || (lower.contains("/aip/") && (lower.contains("fb") || lower.contains("fdb")));
    }

    private void waitForFeedbackAcknowledgement() {
        long deadline = System.currentTimeMillis() + FEEDBACK_SEND_ACK_MS;
        while (System.currentTimeMillis() < deadline) {
            if (feedbackSendAcknowledged()) {
                return;
            }
            page.waitForTimeout(FEEDBACK_UI_POLL_MS);
        }
    }

    private boolean waitForFeedbackInputCleared(Locator input, String sentText) {
        long deadline = System.currentTimeMillis() + FEEDBACK_SEND_ACK_MS;
        while (System.currentTimeMillis() < deadline) {
            try {
                String value = input.inputValue();
                if (value == null || value.isBlank() || !value.equals(sentText)) {
                    log.debug("Feedback input cleared after send (value='{}')", value);
                    return true;
                }
            } catch (PlaywrightException ex) {
                log.debug("Feedback input no longer visible after send");
                return true;
            }
            page.waitForTimeout(300);
        }
        log.warn("Feedback may not have been sent; input still contains submitted text");
        return false;
    }

    private static int feedbackInputMaxLength(Locator input) {
        try {
            String max = input.getAttribute("maxlength");
            if (max != null && !max.isBlank()) {
                return Integer.parseInt(max.strip());
            }
        } catch (NumberFormatException ignored) {
            // use default
        }
        return 200;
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
            page.waitForTimeout(REPLY_POLL_MS);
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

    private String enrichAnswerAfterReply(String baseAnswer) {
        var pw = properties.getPlaywright();
        if (!pw.isEnrichResultQuery() || pw.getResultQueryMaxWaitMs() <= 0) {
            return baseAnswer;
        }
        return enrichWithResultQueryData(baseAnswer);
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
        long clickTimeout = properties.getPlaywright().getResultQueryClickTimeoutMs();
        try {
            page.waitForResponse(
                    response -> {
                        String url = response.url();
                        return url.contains("getExplSvcRst") || url.contains("/aip/");
                    },
                    new Page.WaitForResponseOptions().setTimeout(clickTimeout),
                    () -> resultBtn.click(new Locator.ClickOptions().setTimeout(clickTimeout)));
        } catch (PlaywrightException ex) {
            log.debug("Result query API wait skipped, using DOM polling: {}", ex.getMessage());
            if (resultBtn.isVisible()) {
                resultBtn.click(new Locator.ClickOptions().setForce(true).setTimeout(clickTimeout));
            }
        }
        waitForResultQueryContent(bubble);
    }

    private void waitForResultQueryContent(Locator bubble) {
        long configured = properties.getPlaywright().getResultQueryMaxWaitMs();
        long maxWaitMs = Math.min(configured, properties.getPlaywright().getResponseWaitMs());
        long deadline = System.currentTimeMillis() + maxWaitMs;
        while (System.currentTimeMillis() < deadline) {
            if (!scrapeResultTables(bubble).isBlank()) {
                page.waitForTimeout(120);
                return;
            }
            if (!scrapeVisibleInsightLayer().isBlank()) {
                page.waitForTimeout(120);
                return;
            }
            page.waitForTimeout(150);
        }
        log.debug("Result query content wait ended after {} ms", maxWaitMs);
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