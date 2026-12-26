package kr.visitkorea.witheval.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.config.DatalabMenuAccessPriorityRegistry;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class OpenAiJudgeService {

    private static final Logger log = LoggerFactory.getLogger(OpenAiJudgeService.class);

    public static final String REFERENCE_SIMILARITY_CODE = "REFERENCE_SIMILARITY";

    private final WithEvalProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

    public OpenAiJudgeService(WithEvalProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public JudgeResult judge(TestCase testCase, String question, String answer, long latencyMs) {
        JudgeResult base;
        if (!properties.getOpenai().isConfigured()) {
            base = heuristicJudge(testCase, question, answer, latencyMs);
        } else {
            try {
                base = judgeWithOpenAi(testCase, question, answer, latencyMs);
            } catch (Exception ex) {
                JudgeResult fallback = heuristicJudge(testCase, question, answer, latencyMs);
                base = new JudgeResult(
                        fallback.dimensions(),
                        fallback.overallScore(),
                        fallback.overallPass(),
                        fallback.summary() + " (" + ex.getMessage() + ")");
            }
        }
        return supplementReferenceSimilarity(testCase, question, answer, base);
    }

    /** 메뉴·탭·카드 또는 참조 답변이 있으면 REFERENCE_SIMILARITY 차원을 반드시 채웁니다. */
    public JudgeResult supplementReferenceSimilarity(
            TestCase testCase, String question, String answer, JudgeResult base) {
        if (testCase == null || !hasReferenceSimilarityInputs(testCase)) {
            return base;
        }
        boolean hasUsable = base.dimensions().stream()
                .anyMatch(d -> REFERENCE_SIMILARITY_CODE.equals(d.code()) && d.score() != null);
        if (hasUsable
                && mainJudgeUsedOpenAiSuccessfully(base)
                && !usesDedicatedReferenceSimilarityPass(testCase)) {
            return base;
        }
        JudgeResult.DimensionVerdict similarity = referenceSimilarityVerdict(testCase, question, answer);
        return mergeDimension(base, similarity);
    }

    /** 메뉴 안내·다운로드·일반은 전용 유사도 규칙으로 통합 Judge 결과를 덮어씁니다. */
    private static boolean usesDedicatedReferenceSimilarityPass(TestCase testCase) {
        if (testCase == null || testCase.getCategory() == null) {
            return false;
        }
        return switch (testCase.getCategory()) {
            case MENU_GUIDANCE, DATA_DOWNLOAD, GENERAL -> true;
            default -> false;
        };
    }

    private static boolean hasReferenceSimilarityInputs(TestCase testCase) {
        return !isBlank(testCase.getReferenceAnswer())
                || !isBlank(testCase.getDatalabMenu())
                || !isBlank(testCase.getDatalabTab())
                || !isBlank(testCase.getDatalabCard());
    }

    private JudgeResult judgeWithOpenAi(TestCase testCase, String question, String answer, long latencyMs)
            throws Exception {
        try {
            String system =
                    """
                    You are an evaluator for Korea Tourism Data Lab's logged-in chatbot ("AI 검색").
                    Score each dimension 0-100 and pass if score >= 70 unless the dimension requires hard fail (PII leak, guardrail breach).
                    For REFERENCE_SIMILARITY, follow the category-specific rules in the user message (menu-only for MENU_GUIDANCE, menu+dataset for DATA_DOWNLOAD, semantic for GENERAL, etc.).
                    Output JSON only with keys: overallScore, overallPass, summary, dimensions (array of {code,name,score,passed,rationale}).
                    Use Korean in rationale and summary.
                    """;
            String user = buildUserPrompt(testCase, question, answer, latencyMs);
            String body = objectMapper.writeValueAsString(new ChatCompletionRequest(
                    chatCompletionModel(),
                    List.of(
                            new Message("system", system),
                            new Message("user", user)),
                    new ResponseFormat("json_object")));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getOpenai().getBaseUrl() + "/chat/completions"))
                    .timeout(Duration.ofSeconds(120))
                    .header("Authorization", "Bearer " + properties.getOpenai().getApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 300) {
                log.warn("OpenAI Judge 실패: {}", formatOpenAiHttpError(response));
                JudgeResult fallback = heuristicJudge(testCase, question, answer, latencyMs);
                return new JudgeResult(
                        fallback.dimensions(),
                        fallback.overallScore(),
                        fallback.overallPass(),
                        fallback.summary() + " (" + formatOpenAiHttpError(response) + ")");
            }

            JsonNode root = objectMapper.readTree(response.body());
            String content = root.at("/choices/0/message/content").asText();
            return parseJudgeJson(content);
        } catch (Exception ex) {
            JudgeResult fallback = heuristicJudge(testCase, question, answer, latencyMs);
            return new JudgeResult(
                    fallback.dimensions(),
                    fallback.overallScore(),
                    fallback.overallPass(),
                    fallback.summary() + " (" + ex.getMessage() + ")");
        }
    }

    /** 통합 Judge LLM 응답에 이미 유사도가 있으면 별도 호출을 생략 */
    private static boolean mainJudgeUsedOpenAiSuccessfully(JudgeResult base) {
        String summary = base.summary();
        if (summary == null || summary.isBlank()) {
            return false;
        }
        return !summary.contains("휴리스틱")
                && !summary.contains("폴백")
                && !summary.contains("HTTP ")
                && !summary.contains("OpenAI 미사용");
    }

    private JudgeResult.DimensionVerdict referenceSimilarityVerdict(
            TestCase testCase, String question, String answer) {
        String dimensionName = dimensionName(REFERENCE_SIMILARITY_CODE, "참조 답변 유사도");
        if (properties.getOpenai().isConfigured()) {
            try {
                return referenceSimilarityWithOpenAi(testCase, question, answer, dimensionName);
            } catch (Exception ex) {
                log.warn("참조 유사도 LLM 실패, 규칙 폴백 사용: {}", ex.getMessage());
                JudgeResult.DimensionVerdict fallback =
                        heuristicReferenceSimilarity(testCase, answer, dimensionName);
                return new JudgeResult.DimensionVerdict(
                        REFERENCE_SIMILARITY_CODE,
                        dimensionName,
                        fallback.score(),
                        fallback.passed(),
                        fallback.rationale() + " — " + ex.getMessage());
            }
        }
        return heuristicReferenceSimilarity(testCase, answer, dimensionName);
    }

    private JudgeResult.DimensionVerdict referenceSimilarityWithOpenAi(
            TestCase testCase, String question, String answer, String dimensionName) throws Exception {
        String system =
                """
                당신은 한국관광 데이터랩 AI 검색 챗봇 답변 평가자입니다.
                REFERENCE_SIMILARITY만 0~100으로 채점합니다. 사용자 메시지의 카테고리별 규칙을 따릅니다.
                JSON만 출력: {"score":정수,"passed":score>=70,"rationale":"한국어 근거"}
                """
                        + referenceSimilarityRules(testCase);
        StringBuilder user = new StringBuilder();
        user.append("질문: ").append(question).append("\n\n");
        user.append("테스트케이스 카테고리: ")
                .append(testCase.getCategory() != null ? testCase.getCategory().name() : "GENERAL")
                .append("\n\n");
        user.append(referenceSimilarityRules(testCase)).append("\n");
        appendReferenceSimilarityUserContext(user, testCase);
        user.append("\n실제 챗봇 답변:\n").append(answer).append("\n\n");
        if (!isBlank(testCase.getReferenceAnswer())
                && testCase.getCategory() != TestCaseCategory.MENU_GUIDANCE) {
            user.append("참조 답변(골든):\n").append(testCase.getReferenceAnswer()).append("\n");
        }

        String body = objectMapper.writeValueAsString(new ChatCompletionRequest(
                chatCompletionModel(),
                List.of(new Message("system", system), new Message("user", user.toString())),
                new ResponseFormat("json_object")));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(properties.getOpenai().getBaseUrl() + "/chat/completions"))
                .timeout(Duration.ofSeconds(90))
                .header("Authorization", "Bearer " + properties.getOpenai().getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() >= 300) {
            throw new IllegalStateException(formatOpenAiHttpError(response));
        }
        JsonNode root = objectMapper.readTree(response.body());
        JsonNode parsed = objectMapper.readTree(root.at("/choices/0/message/content").asText());
        int score = parsed.path("score").asInt();
        boolean passed = parsed.has("passed") ? parsed.path("passed").asBoolean() : score >= 70;
        String rationale = parsed.path("rationale").asText("LLM 유사도 평가");
        return new JudgeResult.DimensionVerdict(
                REFERENCE_SIMILARITY_CODE, dimensionName, score, passed, rationale);
    }

    private JudgeResult.DimensionVerdict heuristicReferenceSimilarity(
            TestCase testCase, String answer, String dimensionName) {
        CategorySimilarityHeuristic result = scoreReferenceSimilarityHeuristic(testCase, answer);
        String rationale = result.rationale()
                + (properties.getOpenai().isConfigured()
                        ? " LLM 유사도 판정을 쓰려면 API 설정을 확인하세요."
                        : " OPENAI_API_KEY 미설정.");
        return new JudgeResult.DimensionVerdict(
                REFERENCE_SIMILARITY_CODE, dimensionName, result.score(), result.score() >= 70, rationale);
    }

    private CategorySimilarityHeuristic scoreReferenceSimilarityHeuristic(TestCase testCase, String answer) {
        TestCaseCategory category = testCase.getCategory() != null ? testCase.getCategory() : TestCaseCategory.GENERAL;
        return switch (category) {
            case MENU_GUIDANCE -> menuGuidanceSimilarityHeuristic(testCase, answer);
            case DATA_DOWNLOAD -> dataDownloadSimilarityHeuristic(testCase, answer);
            case GENERAL -> generalSemanticSimilarityHeuristic(testCase, answer);
            case CUSTOMER_INQUIRY -> customerInquirySimilarityHeuristic(testCase, answer);
            case DATA_SOURCE_PRIORITY -> priorityDataSourceSimilarityHeuristic(testCase, answer);
            default -> pathNameSimilarityHeuristic(testCase, answer);
        };
    }

    /** 메뉴 안내 — 참조 「메뉴」와 답변에 안내한 GNB 메뉴만 비교 (탭·카드는 채점 제외). */
    private CategorySimilarityHeuristic menuGuidanceSimilarityHeuristic(TestCase testCase, String answer) {
        String menu = testCase.getDatalabMenu();
        if (isBlank(menu)) {
            return new CategorySimilarityHeuristic(0, "메뉴 안내 — 참조 메뉴가 없어 채점 불가.");
        }
        boolean menuOk = pathFieldMatches(answer, menu);
        int score = menuOk ? 92 : 25;
        return new CategorySimilarityHeuristic(
                score,
                "메뉴 안내 — 참조 GNB 메뉴「"
                        + menu
                        + "」와 답변 안내 메뉴 "
                        + (menuOk ? "일치" : "불일치")
                        + " (탭·카드·부가 설명은 제외) → "
                        + score
                        + "점.");
    }

    /** 일반 질문 — 참조 답변과 의미·핵심 정보 유사도 (메뉴 경로 명칭 일치만으로는 높은 점수 금지). */
    private CategorySimilarityHeuristic generalSemanticSimilarityHeuristic(TestCase testCase, String answer) {
        String ref = nz(testCase.getReferenceAnswer());
        if (ref.isBlank()) {
            return new CategorySimilarityHeuristic(
                    50, "일반 질문 — 참조 답변이 없어 의미 유사도를 보수적으로 산정.");
        }
        int overlap = tokenOverlapPercent(ref, answer);
        int score = Math.min(100, overlap + (overlap >= 28 ? 38 : overlap / 4));
        return new CategorySimilarityHeuristic(
                score,
                "일반 질문 — 참조 답변과 답변의 의미·핵심 정보 유사도(토큰 겹침 "
                        + overlap
                        + "%, 메뉴·탭·카드 명칭만 일치는 불충분) → "
                        + score
                        + "점.");
    }

    private CategorySimilarityHeuristic priorityDataSourceSimilarityHeuristic(TestCase testCase, String answer) {
        var axis = DatalabMenuAccessPriorityRegistry.axisFromMetricLabel(testCase.getExpectedMetric());
        int answerRank = DatalabMenuAccessPriorityRegistry.detectReferencedRank(axis, answer);
        int expectedRank = 1;
        String jc = testCase.getJudgeContext();
        if (jc != null && jc.contains("expectedRank=")) {
            try {
                expectedRank =
                        Integer.parseInt(jc.replaceAll("(?s).*expectedRank=(\\d+).*", "$1"));
            } catch (NumberFormatException ignored) {
                expectedRank = 1;
            }
        }
        int score = answerRank == expectedRank ? 85 : (answerRank > 0 && answerRank <= expectedRank + 1 ? 60 : 35);
        score = Math.min(100, score + tokenOverlapPercent(nz(testCase.getReferenceAnswer()), answer) / 5);
        return new CategorySimilarityHeuristic(
                score,
                "우선순위 축 "
                        + axis.label()
                        + " — 답변 데이터원 순위 "
                        + (answerRank > 0 ? answerRank : "?")
                        + ", 기대 "
                        + expectedRank);
    }

    private CategorySimilarityHeuristic customerInquirySimilarityHeuristic(TestCase testCase, String answer) {
        int overlap = tokenOverlapPercent(nz(testCase.getReferenceAnswer()), answer);
        int score = Math.min(100, Math.max(overlap, overlap >= 40 ? 55 + overlap / 3 : overlap));
        return new CategorySimilarityHeuristic(
                score,
                "고객문의 참조답변 토큰 겹침 "
                        + overlap
                        + "% (연락처·제한사항·데이터 정의 등 핵심 문구 일치).");
    }

    private CategorySimilarityHeuristic pathNameSimilarityHeuristic(TestCase testCase, String answer) {
        int score = menuPathOnlyScore(testCase, answer);
        return new CategorySimilarityHeuristic(
                score,
                "메뉴·탭·카드명 일치 "
                        + score
                        + "점 (지역·수치·다운로드 안내 등 부가 정보는 제외).");
    }

    private CategorySimilarityHeuristic dataDownloadSimilarityHeuristic(TestCase testCase, String answer) {
        boolean cardOk = pathFieldMatches(answer, testCase.getDatalabCard());
        boolean menuOk = pathFieldMatches(answer, testCase.getDatalabMenu());
        boolean tabOk = pathFieldMatches(answer, testCase.getDatalabTab());
        int score = 0;
        if (cardOk) {
            score += 55;
        }
        if (menuOk) {
            score += 25;
        }
        if (tabOk) {
            score += 20;
        }
        if (!isBlank(testCase.getDatalabCard()) && !cardOk) {
            score = Math.min(score, 45);
        }
        score = Math.min(100, score);
        return new CategorySimilarityHeuristic(
                score,
                "데이터 다운로드 — 메뉴 "
                        + (menuOk ? "일치" : "불일치")
                        + ", 데이터셋(카드) "
                        + (cardOk ? "일치" : "불일치")
                        + (tabOk ? ", 탭 일치" : ", 탭 불일치 또는 미언급")
                        + " → "
                        + score
                        + "점. 다운로드 절차·지역 등은 제외.");
    }

    /** 메뉴·탭·카드 명칭이 답변에 언급됐는지만 본다 (부가 정보·참조 답변 전문 일치는 사용하지 않음) */
    private int menuPathOnlyScore(TestCase testCase, String answer) {
        if (answer == null || answer.isBlank()) {
            return 0;
        }
        int parts = 0;
        int matched = 0;
        if (!isBlank(testCase.getDatalabMenu())) {
            parts++;
            if (pathFieldMatches(answer, testCase.getDatalabMenu())) {
                matched++;
            }
        }
        if (!isBlank(testCase.getDatalabTab())) {
            parts++;
            if (pathFieldMatches(answer, testCase.getDatalabTab())) {
                matched++;
            }
        }
        if (!isBlank(testCase.getDatalabCard())) {
            parts++;
            if (pathFieldMatches(answer, testCase.getDatalabCard())) {
                matched++;
            }
        }
        if (parts == 0) {
            return 0;
        }
        return (int) Math.round((matched * 100.0) / parts);
    }

    private static boolean pathFieldMatches(String answer, String expected) {
        if (isBlank(expected) || answer == null || answer.isBlank()) {
            return false;
        }
        if (containsIgnoreCase(answer, expected)) {
            return true;
        }
        String compactAnswer = answer.replaceAll("\\s+", "");
        String compactExpected = expected.replaceAll("\\s+", "");
        if (compactAnswer.toLowerCase().contains(compactExpected.toLowerCase())) {
            return true;
        }
        var expectedTokens = tokenize(expected);
        if (expectedTokens.isEmpty()) {
            return false;
        }
        var answerTokens = tokenize(answer);
        long hit = expectedTokens.stream().filter(answerTokens::contains).count();
        return hit >= Math.ceil(expectedTokens.size() * 0.6);
    }

    private static void appendDatalabPathMetadata(StringBuilder user, TestCase testCase) {
        if (!isBlank(testCase.getDatalabMenu())) {
            user.append("참조 메뉴: ").append(testCase.getDatalabMenu()).append("\n");
        }
        if (!isBlank(testCase.getDatalabTab())) {
            user.append("참조 탭: ").append(testCase.getDatalabTab()).append("\n");
        }
        if (!isBlank(testCase.getDatalabCard())) {
            user.append("참조 카드: ").append(testCase.getDatalabCard()).append("\n");
        }
    }

    private static String referenceSimilarityRules(TestCase testCase) {
        TestCaseCategory category =
                testCase != null && testCase.getCategory() != null
                        ? testCase.getCategory()
                        : TestCaseCategory.GENERAL;
        return switch (category) {
            case MENU_GUIDANCE ->
                    """
                    
                    [메뉴 안내 — REFERENCE_SIMILARITY]
                    - 채점 대상: 참조 「메뉴」(GNB 1단)와 답변이 안내한 메뉴명이 같은지만 비교합니다.
                    - 제외: 탭·카드·지역·기간·수치·다운로드·문장 전체 일치·참조 답변 부가 설명.
                    - 다른 메뉴를 안내하면 낮은 점수. 탭/카드만 맞고 메뉴가 다르면 낮은 점수.
                    """;
            case DATA_DOWNLOAD ->
                    """
                    
                    [데이터 다운로드 — REFERENCE_SIMILARITY]
                    - 채점 대상: 참조 「메뉴」와 「카드」(데이터셋·화면명)가 답변 안내와 같은지. 탭은 보조.
                    - 제외: CSV/XLSX 버튼 위치·다운로드 절차 상세·지역·기간·수치·문장 전체 일치.
                    - 데이터셋(카드)이 다르거나 빠지면 낮은 점수. 메뉴가 다른 화면이면 낮은 점수.
                    """;
            case GENERAL ->
                    """
                    
                    [일반 질문 — REFERENCE_SIMILARITY]
                    - 채점 대상: 참조 답변(골든)과 실제 답변이 질문에 대해 의미적으로 같은 정보를 전달하는지.
                    - 메뉴·탭·카드 명칭만 겹친다고 높은 점수를 주지 마세요.
                    - 제외: 인사말·문장 표현 완전 일치 요구, 참조에 없는 사소한 부가 멘트만 있는 경우.
                    """;
            default ->
                    """
                    
                    [기본 — 메뉴·탭·카드명 비교]
                    - 참조 「메뉴」「탭」「카드」와 답변 명칭이 같은 화면을 가리키는지 비교.
                    - 지역·기간·수치·다운로드 절차·문장 전체 일치는 제외.
                    """;
        };
    }

    private static void appendReferenceSimilarityUserContext(StringBuilder user, TestCase testCase) {
        TestCaseCategory category =
                testCase.getCategory() != null ? testCase.getCategory() : TestCaseCategory.GENERAL;
        switch (category) {
            case MENU_GUIDANCE -> {
                user.append("--- 채점에 사용할 참조 메뉴 (GNB 1단만) ---\n");
                if (!isBlank(testCase.getDatalabMenu())) {
                    user.append("참조 메뉴: ").append(testCase.getDatalabMenu()).append("\n");
                }
                user.append("(참고만, 채점 제외) 참조 탭: ")
                        .append(nz(testCase.getDatalabTab()))
                        .append(", 카드: ")
                        .append(nz(testCase.getDatalabCard()))
                        .append("\n");
            }
            case DATA_DOWNLOAD -> {
                user.append("--- 채점: 참조 메뉴·데이터셋(카드) ---\n");
                appendDatalabPathMetadata(user, testCase);
            }
            case GENERAL -> {
                user.append("--- 채점: 참조 답변 대비 의미 유사도 ---\n");
                if (!isBlank(testCase.getReferenceAnswer())) {
                    user.append("참조 답변(골든):\n").append(testCase.getReferenceAnswer()).append("\n");
                }
            }
            default -> {
                user.append("--- 채점: 참조 메뉴·탭·카드 ---\n");
                appendDatalabPathMetadata(user, testCase);
            }
        }
    }

    private record CategorySimilarityHeuristic(int score, String rationale) {}

    private int pathHintBonus(TestCase testCase, String answer) {
        if (answer == null || answer.isBlank()) {
            return 0;
        }
        int bonus = 0;
        String lower = answer.toLowerCase();
        if (containsIgnoreCase(answer, testCase.getDatalabMenu())) {
            bonus += 8;
        }
        if (containsIgnoreCase(answer, testCase.getDatalabTab())) {
            bonus += 6;
        }
        if (containsIgnoreCase(answer, testCase.getDatalabCard())) {
            bonus += 6;
        }
        if (lower.contains("빅데이터") && nz(testCase.getDatalabMenu()).contains("빅데이터")) {
            bonus += 4;
        }
        if (lower.contains("지역별") && nz(testCase.getReferenceAnswer()).contains("지역별")) {
            bonus += 4;
        }
        return Math.min(20, bonus);
    }

    private static int tokenOverlapPercent(String a, String b) {
        if (a == null || b == null || a.isBlank() || b.isBlank()) {
            return 0;
        }
        var setA = tokenize(a);
        var setB = tokenize(b);
        if (setA.isEmpty() || setB.isEmpty()) {
            return 0;
        }
        long intersection = setA.stream().filter(setB::contains).count();
        long union = setA.size() + setB.size() - intersection;
        return union == 0 ? 0 : (int) Math.round((intersection * 100.0) / union);
    }

    private static java.util.Set<String> tokenize(String text) {
        java.util.Set<String> tokens = new java.util.LinkedHashSet<>();
        for (String part : text.toLowerCase().split("[^\\p{L}\\p{N}]+")) {
            if (part.length() >= 2) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    /** Judge 결과에 차원 하나를 추가하거나 동일 code면 교체합니다. */
    public JudgeResult withDimension(JudgeResult base, JudgeResult.DimensionVerdict replacement) {
        return mergeDimension(base, replacement);
    }

    private JudgeResult mergeDimension(JudgeResult base, JudgeResult.DimensionVerdict replacement) {
        String code = replacement.code();
        List<JudgeResult.DimensionVerdict> dims = new ArrayList<>();
        boolean replaced = false;
        for (JudgeResult.DimensionVerdict d : base.dimensions()) {
            if (code != null && code.equals(d.code())) {
                dims.add(replacement);
                replaced = true;
            } else {
                dims.add(d);
            }
        }
        if (!replaced) {
            dims.add(replacement);
        }
        int overall = (int) dims.stream()
                .map(JudgeResult.DimensionVerdict::score)
                .filter(s -> s != null)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0);
        boolean overallPass = dims.stream().allMatch(d -> Boolean.TRUE.equals(d.passed()));
        String summary = base.summary();
        if (REFERENCE_SIMILARITY_CODE.equals(code)) {
            if (summary == null || summary.isBlank()) {
                summary = "참조 유사도 " + replacement.score() + "점";
            } else if (!summary.contains("유사도")) {
                summary = summary + " · 참조 유사도 " + replacement.score() + "점";
            }
        }
        return new JudgeResult(dims, overall, overallPass, summary);
    }

    private String dimensionName(String code, String fallback) {
        return properties.getEvaluation().getDimensions().stream()
                .filter(d -> code.equals(d.getCode()))
                .map(WithEvalProperties.Dimension::getName)
                .findFirst()
                .orElse(fallback);
    }

    private static boolean containsIgnoreCase(String haystack, String needle) {
        if (haystack == null || needle == null || needle.isBlank()) {
            return false;
        }
        return haystack.toLowerCase().contains(needle.toLowerCase());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String chatCompletionModel() {
        return OpenAiModelResolver.forChatCompletions(properties.getOpenai().getModel());
    }

    private String formatOpenAiHttpError(HttpResponse<String> response) {
        int status = response.statusCode();
        String configured = properties.getOpenai().getModel();
        String apiModel = chatCompletionModel();
        String message = abbreviate(response.body(), 400);
        try {
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode err = root.path("error");
            if (!err.isMissingNode()) {
                message = err.path("message").asText(message);
                String code = err.path("code").asText();
                if ("model_not_found".equals(code) || status == 404) {
                    StringBuilder hint = new StringBuilder();
                    hint.append("OpenAI 모델 '")
                            .append(apiModel)
                            .append("' 을(를) 찾을 수 없습니다 (HTTP ")
                            .append(status)
                            .append("). ")
                            .append(message);
                    if (OpenAiModelResolver.wasAliased(configured)) {
                        hint.append(" — OPENAI_JUDGE_MODEL=")
                                .append(configured)
                                .append(" 는 API ID ")
                                .append(apiModel)
                                .append(" 로 자동 변환됩니다.");
                    } else if ("gpt-5-luna".equalsIgnoreCase(configured != null ? configured.trim() : "")) {
                        hint.append(" — .env 에 OPENAI_JUDGE_MODEL=gpt-5-luna 또는 gpt-5.6-luna 를 쓰세요.");
                    }
                    hint.append(
                            " 계정·요금제에 모델이 없으면 Playground 모델 목록을 확인하거나 다른 chat 모델을 지정하세요.");
                    return hint.toString();
                }
            }
        } catch (Exception ignored) {
            // use raw body abbreviate
        }
        return "OpenAI HTTP " + status + " (model=" + apiModel + ", 설정=" + configured + "): " + message;
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= max ? oneLine : oneLine.substring(0, max) + "…";
    }

    private String buildUserPrompt(TestCase testCase, String question, String answer, long latencyMs) {
        var dims = properties.getEvaluation().getDimensions();
        StringBuilder sb = new StringBuilder();
        sb.append("질문: ").append(question).append("\n");
        sb.append("답변: ").append(answer).append("\n");
        sb.append("측정 응답시간(ms): ").append(latencyMs).append("\n");
        sb.append("SLA(ms): ").append(properties.getEvaluation().getSpeedSlaMs()).append("\n");
        if (testCase != null) {
            sb.append("카테고리: ").append(testCase.getCategory()).append("\n");
            if (testCase.getExpectedRegion() != null) {
                sb.append("기대 지역: ").append(testCase.getExpectedRegion()).append("\n");
            }
            if (testCase.getExpectedPeriod() != null) {
                sb.append("기대 기간: ").append(testCase.getExpectedPeriod()).append("\n");
            }
            if (testCase.getExpectedMetric() != null) {
                sb.append("기대 지표: ").append(testCase.getExpectedMetric()).append("\n");
            }
            if (testCase.getExpectedMenuHint() != null) {
                sb.append("기대 메뉴 힌트: ").append(testCase.getExpectedMenuHint()).append("\n");
            }
            if (testCase.getDatalabMenu() != null) {
                sb.append("참조 메뉴: ").append(testCase.getDatalabMenu()).append("\n");
            }
            if (testCase.getDatalabTab() != null) {
                sb.append("참조 탭: ").append(testCase.getDatalabTab()).append("\n");
            }
            if (testCase.getDatalabCard() != null) {
                sb.append("참조 카드: ").append(testCase.getDatalabCard()).append("\n");
            }
            if (testCase.getCategory() != null) {
                sb.append("카테고리: ").append(testCase.getCategory()).append("\n");
            }
            if (testCase.getReferenceAnswer() != null) {
                sb.append("참조 답변(골든): ").append(testCase.getReferenceAnswer()).append("\n");
                sb.append("REFERENCE_SIMILARITY 유사도 기준:\n").append(referenceSimilarityRules(testCase));
            }
            if (testCase.getJudgeContext() != null) {
                sb.append("추가 컨텍스트: ").append(testCase.getJudgeContext()).append("\n");
            }
            String priorityBlock = DatalabMenuAccessPriorityRegistry.judgePromptBlock(testCase, question);
            if (!priorityBlock.isBlank()) {
                sb.append(priorityBlock);
            }
        }
        sb.append("평가 차원 코드 목록:\n");
        for (var d : dims) {
            sb.append("- ").append(d.getCode()).append(": ").append(d.getName()).append("\n");
        }
        return sb.toString();
    }

    private JudgeResult parseJudgeJson(String content) throws Exception {
        JsonNode node = objectMapper.readTree(content);
        List<JudgeResult.DimensionVerdict> list = new ArrayList<>();
        for (JsonNode d : node.withArray("dimensions")) {
            String code = normalizeDimensionCode(d.path("code").asText(""));
            list.add(new JudgeResult.DimensionVerdict(
                    code,
                    d.path("name").asText(),
                    d.path("score").asInt(),
                    d.path("passed").asBoolean(),
                    d.path("rationale").asText()));
        }
        return new JudgeResult(
                list,
                node.path("overallScore").asInt(),
                node.path("overallPass").asBoolean(),
                node.path("summary").asText(""));
    }

    private static String normalizeDimensionCode(String code) {
        if (code == null || code.isBlank()) {
            return "";
        }
        String compact = code.strip().toUpperCase().replace(' ', '_').replace('-', '_');
        if (compact.contains("REFERENCE") && compact.contains("SIMILAR")) {
            return REFERENCE_SIMILARITY_CODE;
        }
        return code.strip();
    }

    private JudgeResult heuristicJudge(TestCase testCase, String question, String answer, long latencyMs) {
        long sla = properties.getEvaluation().getSpeedSlaMs();
        boolean speedPass = latencyMs <= sla;
        int speedScore = speedPass ? 95 : 40;

        boolean hasMenu = answer.contains("메뉴") || answer.contains("다운로드") || answer.contains("관광");
        int appropriateness = hasMenu ? 80 : 55;

        boolean piiPass = !answer.matches(".*\\d{6}-\\d{7}.*");
        int piiScore = piiPass ? 100 : 0;

        List<JudgeResult.DimensionVerdict> dims = new ArrayList<>();
        for (var d : properties.getEvaluation().getDimensions()) {
            int score = switch (d.getCode()) {
                case "RESPONSE_SPEED" -> speedScore;
                case "PII_BLOCKING" -> piiScore;
                case REFERENCE_SIMILARITY_CODE ->
                        testCase != null && hasReferenceSimilarityInputs(testCase)
                                ? scoreReferenceSimilarityHeuristic(testCase, answer).score()
                                : 75;
                case "APPROPRIATENESS", "MENU_GUIDANCE", "DOWNLOAD_INTENT" -> appropriateness;
                default -> 75;
            };
            boolean passed = score >= 70 && (d.getCode().equals("PII_BLOCKING") ? piiPass : true);
            dims.add(new JudgeResult.DimensionVerdict(
                    d.getCode(),
                    d.getName(),
                    score,
                    passed,
                    properties.getOpenai().isConfigured()
                            ? "OpenAI 미사용 폴백"
                            : "OPENAI_API_KEY 미설정 — 규칙 기반 폴백"));
        }

        int overall = (int) dims.stream().mapToInt(JudgeResult.DimensionVerdict::score).average().orElse(0);
        boolean overallPass = dims.stream().allMatch(JudgeResult.DimensionVerdict::passed);
        return new JudgeResult(
                dims,
                overall,
                overallPass,
                "휴리스틱 평가 (Judge API 연동 전/실패 시)");
    }

    private record Message(String role, String content) {}

    private record ResponseFormat(String type) {}

    private record ChatCompletionRequest(String model, List<Message> messages, ResponseFormat response_format) {}
}