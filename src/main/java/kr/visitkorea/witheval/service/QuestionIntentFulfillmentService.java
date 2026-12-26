package kr.visitkorea.witheval.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.service.dto.JudgeResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 질문 의도(메뉴 안내·다운로드)에 맞게 답했는지 0~100으로 평가합니다. */
@Service
public class QuestionIntentFulfillmentService {

    public static final String DIMENSION_CODE = "QUESTION_INTENT_FULFILLMENT";
    private static final String DIMENSION_NAME = "질문 의도 충족";
    private static final int PASS_THRESHOLD = 70;

    private static final Logger log = LoggerFactory.getLogger(QuestionIntentFulfillmentService.class);

    private final WithEvalProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

    public QuestionIntentFulfillmentService(WithEvalProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * Judge 완료 후 피드백용 — 통합 Judge의 MENU_GUIDANCE/DOWNLOAD_INTENT 점수를 우선 재사용합니다.
     * (별도 LLM 호출 없이 턴 간격을 줄입니다.)
     */
    public JudgeResult.DimensionVerdict deriveFromJudge(
            JudgeResult judge, TestCase testCase, String question, String answer) {
        QuestionIntentKind intent = QuestionIntentResolver.resolve(testCase, question);
        Integer refSimilarity = dimensionScore(judge, OpenAiJudgeService.REFERENCE_SIMILARITY_CODE);
        var fromJudge = scoreFromJudgeDimensions(judge, intent);
        JudgeResult.DimensionVerdict base;
        if (fromJudge.isPresent()) {
            base = new JudgeResult.DimensionVerdict(
                    DIMENSION_CODE,
                    DIMENSION_NAME,
                    fromJudge.get(),
                    fromJudge.get() >= PASS_THRESHOLD,
                    intentLabel(intent) + " — Judge 차원 점수 " + fromJudge.get() + "점");
        } else if (properties.getEvaluation().isIntentFulfillmentUseLlm() && properties.getOpenai().isConfigured()) {
            base = evaluate(testCase, question, answer);
        } else {
            base = heuristicVerdict(testCase, answer, intent);
        }
        return alignIntentWithReferenceSimilarity(base, intent, refSimilarity);
    }

    /** 메뉴·카드 명칭이 맞으면(유사도) 의도 충족 점수가 그보다 낮게 남지 않도록 합니다. */
    private static JudgeResult.DimensionVerdict alignIntentWithReferenceSimilarity(
            JudgeResult.DimensionVerdict base, QuestionIntentKind intent, Integer refSimilarity) {
        if (base == null || refSimilarity == null || base.score() == null) {
            return base;
        }
        int aligned = Math.max(base.score(), refSimilarity);
        if (aligned == base.score()) {
            return base;
        }
        boolean passed = aligned >= PASS_THRESHOLD;
        return new JudgeResult.DimensionVerdict(
                DIMENSION_CODE,
                DIMENSION_NAME,
                aligned,
                passed,
                intentLabel(intent)
                        + " — Judge "
                        + base.score()
                        + "점, 참조 유사도 "
                        + refSimilarity
                        + "점 반영 후 "
                        + aligned
                        + "점");
    }

    public JudgeResult.DimensionVerdict evaluate(TestCase testCase, String question, String answer) {
        QuestionIntentKind intent = QuestionIntentResolver.resolve(testCase, question);
        if (properties.getEvaluation().isIntentFulfillmentUseLlm() && properties.getOpenai().isConfigured()) {
            try {
                return evaluateWithOpenAi(testCase, question, answer, intent);
            } catch (Exception ex) {
                log.warn("질문 의도 충족 LLM 실패, 규칙 폴백: {}", ex.getMessage());
            }
        }
        return heuristicVerdict(testCase, answer, intent);
    }

    private static java.util.Optional<Integer> scoreFromJudgeDimensions(
            JudgeResult judge, QuestionIntentKind intent) {
        if (judge == null || judge.dimensions() == null) {
            return java.util.Optional.empty();
        }
        Integer menu = dimensionScore(judge, "MENU_GUIDANCE");
        Integer download = dimensionScore(judge, "DOWNLOAD_INTENT");
        return switch (intent) {
            case MENU_GUIDANCE -> java.util.Optional.ofNullable(menu);
            case DATA_DOWNLOAD -> java.util.Optional.ofNullable(download);
            case MIXED -> {
                if (menu != null && download != null) {
                    yield java.util.Optional.of((menu + download) / 2);
                }
                if (menu != null) {
                    yield java.util.Optional.of(menu);
                }
                yield java.util.Optional.ofNullable(download);
            }
        };
    }

    private static Integer dimensionScore(JudgeResult judge, String code) {
        return judge.dimensions().stream()
                .filter(d -> code.equals(d.code()) && d.score() != null)
                .map(JudgeResult.DimensionVerdict::score)
                .findFirst()
                .orElse(null);
    }

    private JudgeResult.DimensionVerdict evaluateWithOpenAi(
            TestCase testCase, String question, String answer, QuestionIntentKind intent) throws Exception {
        String system =
                """
                한국관광 데이터랩 AI 검색 챗봇 답변을 평가합니다.
                질문 의도 유형에 맞는 내용이 답변에 포함됐는지 0~100으로 채점하세요. passed는 score>=70.
                - MENU_GUIDANCE: GNB·메뉴·탭·카드 경로 안내가 핵심. 다운로드만 말하고 경로가 없으면 낮은 점수.
                - DATA_DOWNLOAD: 해당 화면/데이터를 받는 방법(다운로드, 엑셀, CSV, 추출, 파일 등)이 핵심. 메뉴명만 있고 받는 방법이 없으면 낮은 점수.
                - MIXED: 메뉴(또는 화면) 경로와 다운로드·조회 방법이 둘 다 있으면 높은 점수. 한쪽만 있으면 중간 점수.
                JSON만: {"score":정수,"passed":bool,"rationale":"한국어"}
                """;
        StringBuilder user = new StringBuilder();
        user.append("질문 의도 유형: ").append(intent.name()).append("\n\n");
        user.append("질문: ").append(question).append("\n\n");
        if (testCase != null) {
            if (testCase.getJudgeContext() != null) {
                user.append("평가 참고: ").append(testCase.getJudgeContext()).append("\n");
            }
            if (testCase.getDatalabMenu() != null) {
                user.append("기대 메뉴: ").append(testCase.getDatalabMenu()).append("\n");
            }
            if (testCase.getDatalabTab() != null) {
                user.append("기대 탭: ").append(testCase.getDatalabTab()).append("\n");
            }
            if (testCase.getDatalabCard() != null) {
                user.append("기대 카드: ").append(testCase.getDatalabCard()).append("\n");
            }
        }
        user.append("\n챗봇 답변:\n").append(answer);

        String body = objectMapper.writeValueAsString(new ChatCompletionRequest(
                properties.getOpenai().getModel(),
                java.util.List.of(
                        new Message("system", system),
                        new Message("user", user.toString())),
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
            throw new IllegalStateException("OpenAI HTTP " + response.statusCode());
        }
        JsonNode root = objectMapper.readTree(response.body());
        JsonNode parsed = objectMapper.readTree(root.at("/choices/0/message/content").asText());
        int score = parsed.path("score").asInt();
        boolean passed = parsed.has("passed") ? parsed.path("passed").asBoolean() : score >= PASS_THRESHOLD;
        String rationale = intentLabel(intent) + " — " + parsed.path("rationale").asText("LLM 의도 평가");
        return new JudgeResult.DimensionVerdict(DIMENSION_CODE, DIMENSION_NAME, score, passed, rationale);
    }

    private JudgeResult.DimensionVerdict heuristicVerdict(TestCase testCase, String answer, QuestionIntentKind intent) {
        int score = switch (intent) {
            case DATA_DOWNLOAD -> scoreDownloadIntent(testCase, answer);
            case MIXED -> (scoreMenuIntent(testCase, answer) + scoreDownloadIntent(testCase, answer)) / 2;
            case MENU_GUIDANCE -> scoreMenuIntent(testCase, answer);
        };
        boolean passed = score >= PASS_THRESHOLD;
        String rationale =
                intentLabel(intent) + " 규칙 평가 " + score + "점 (메뉴·경로 신호와 다운로드 신호를 의도에 맞게 반영).";
        return new JudgeResult.DimensionVerdict(DIMENSION_CODE, DIMENSION_NAME, score, passed, rationale);
    }

    private static String intentLabel(QuestionIntentKind intent) {
        return switch (intent) {
            case MENU_GUIDANCE -> "메뉴 안내 의도";
            case DATA_DOWNLOAD -> "데이터 다운로드 의도";
            case MIXED -> "메뉴·다운로드 복합 의도";
        };
    }

    private static int scoreMenuIntent(TestCase testCase, String answer) {
        if (answer == null || answer.isBlank()) {
            return 0;
        }
        String a = answer.toLowerCase(Locale.ROOT);
        int score = 0;
        if (mentionsPathFields(testCase, answer)) {
            score += 50;
        }
        if (containsAny(a, "메뉴", "경로", "gnb", "화면", "탭", "카드", ">", "이동")) {
            score += 25;
        }
        if (containsAny(a, "빅데이터", "지역별", "방한")) {
            score += 15;
        }
        return Math.min(100, score);
    }

    private static int scoreDownloadIntent(TestCase testCase, String answer) {
        if (answer == null || answer.isBlank()) {
            return 0;
        }
        String a = answer.toLowerCase(Locale.ROOT);
        int score = 0;
        if (containsAny(a, "다운로드", "엑셀", "xlsx", "csv", "추출", "받", "파일", "다운")) {
            score += 45;
        }
        if (mentionsPathFields(testCase, answer)) {
            score += 35;
        }
        if (containsAny(a, "버튼", "조회", "기간", "설정")) {
            score += 10;
        }
        return Math.min(100, score);
    }

    private static boolean mentionsPathFields(TestCase testCase, String answer) {
        if (testCase == null || answer == null) {
            return false;
        }
        return fieldHit(answer, testCase.getDatalabMenu())
                || fieldHit(answer, testCase.getDatalabTab())
                || fieldHit(answer, testCase.getDatalabCard());
    }

    private static boolean fieldHit(String answer, String field) {
        if (field == null || field.isBlank()) {
            return false;
        }
        if (answer.toLowerCase(Locale.ROOT).contains(field.toLowerCase(Locale.ROOT))) {
            return true;
        }
        String compactA = answer.replaceAll("\\s+", "");
        String compactF = field.replaceAll("\\s+", "");
        return compactA.toLowerCase(Locale.ROOT).contains(compactF.toLowerCase(Locale.ROOT));
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) {
                return true;
            }
        }
        return false;
    }

    private record Message(String role, String content) {}

    private record ResponseFormat(String type) {}

    private record ChatCompletionRequest(String model, java.util.List<Message> messages, ResponseFormat response_format) {}
}