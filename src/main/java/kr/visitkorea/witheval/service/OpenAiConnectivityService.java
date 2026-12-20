package kr.visitkorea.witheval.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.service.dto.OpenAiHealthReport;
import kr.visitkorea.witheval.service.dto.OpenAiProbeStep;
import org.springframework.stereotype.Service;

@Service
public class OpenAiConnectivityService {

    private final WithEvalProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    public OpenAiConnectivityService(WithEvalProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public OpenAiHealthReport probe() {
        var openai = properties.getOpenai();
        List<OpenAiProbeStep> steps = new ArrayList<>();
        steps.add(configurationStep(openai));

        if (!openai.isConfigured()) {
            return report(steps);
        }

        steps.add(chatCompletionsStep(openai));
        steps.add(referenceSimilarityStyleStep(openai));

        return report(steps);
    }

    private OpenAiHealthReport report(List<OpenAiProbeStep> steps) {
        var openai = properties.getOpenai();
        boolean ok = steps.stream().allMatch(OpenAiProbeStep::ok);
        return new OpenAiHealthReport(
                Instant.now(),
                ok,
                openai.getBaseUrl(),
                openai.getModel(),
                OpenAiModelResolver.forChatCompletions(openai.getModel()),
                maskApiKey(openai.getApiKey()),
                steps);
    }

    private static OpenAiProbeStep configurationStep(WithEvalProperties.OpenAi openai) {
        boolean keyOk = openai.isConfigured();
        boolean modelOk = openai.getModel() != null && !openai.getModel().isBlank();
        boolean urlOk = openai.getBaseUrl() != null && !openai.getBaseUrl().isBlank();
        boolean ok = keyOk && modelOk && urlOk;
        String message = ok
                ? configOkMessage(openai)
                : buildConfigMessage(keyOk, modelOk, urlOk);
        return new OpenAiProbeStep(
                "환경 설정",
                "OPENAI_API_KEY, OPENAI_BASE_URL, OPENAI_JUDGE_MODEL",
                ok,
                null,
                null,
                message);
    }

    private static String configOkMessage(WithEvalProperties.OpenAi openai) {
        String configured = openai.getModel();
        String apiModel = OpenAiModelResolver.forChatCompletions(configured);
        if (OpenAiModelResolver.wasAliased(configured)) {
            return "API 키·base URL·Judge 모델이 설정되어 있습니다. chat/completions 모델 ID: "
                    + apiModel
                    + " (OPENAI_JUDGE_MODEL="
                    + configured
                    + ")";
        }
        return "API 키·base URL·Judge 모델이 설정되어 있습니다.";
    }

    private static String buildConfigMessage(boolean keyOk, boolean modelOk, boolean urlOk) {
        List<String> missing = new ArrayList<>();
        if (!keyOk) {
            missing.add("OPENAI_API_KEY");
        }
        if (!urlOk) {
            missing.add("OPENAI_BASE_URL");
        }
        if (!modelOk) {
            missing.add("OPENAI_JUDGE_MODEL");
        }
        return "미설정: " + String.join(", ", missing);
    }

    private OpenAiProbeStep chatCompletionsStep(WithEvalProperties.OpenAi openai) {
        String body;
        try {
            body = objectMapper.writeValueAsString(new ChatCompletionRequest(
                    OpenAiModelResolver.forChatCompletions(openai.getModel()),
                    List.of(
                            new Message("system", "Reply with JSON only."),
                            new Message("user", "ping")),
                    new ResponseFormat("json_object")));
        } catch (Exception ex) {
            return failStep(
                    "Judge API (chat/completions)",
                    "평가 Judge와 동일 엔드포인트·모델",
                    null,
                    null,
                    "요청 본문 구성 실패: " + ex.getMessage());
        }
        return postProbe(
                "Judge API (chat/completions)",
                "평가 Judge와 동일 엔드포인트·모델",
                openai,
                body,
                root -> {
                    String content = root.at("/choices/0/message/content").asText();
                    if (content == null || content.isBlank()) {
                        return "응답 본문에 assistant content 가 없습니다.";
                    }
                    return "응답 수신 OK (content 길이 " + content.length() + "자)";
                });
    }

    private OpenAiProbeStep referenceSimilarityStyleStep(WithEvalProperties.OpenAi openai) {
        String body;
        try {
            body = objectMapper.writeValueAsString(new ChatCompletionRequest(
                    OpenAiModelResolver.forChatCompletions(openai.getModel()),
                    List.of(
                            new Message(
                                    "system",
                                    """
                                    JSON만 출력: {"score":0,"passed":false,"rationale":"ok"}
                                    """),
                            new Message(
                                    "user",
                                    """
                                    참조: 빅데이터 > 이동통신 > 지역별 방문자수
                                    실제: 빅데이터 메뉴 이동통신 탭 지역별 방문자수
                                    """)),
                    new ResponseFormat("json_object")));
        } catch (Exception ex) {
            return failStep(
                    "참조 유사도 LLM",
                    "REFERENCE_SIMILARITY 전용 호출과 동일 형식",
                    null,
                    null,
                    "요청 본문 구성 실패: " + ex.getMessage());
        }
        return postProbe(
                "참조 유사도 LLM",
                "REFERENCE_SIMILARITY 전용 호출과 동일 형식",
                openai,
                body,
                root -> {
                    JsonNode parsed = objectMapper.readTree(root.at("/choices/0/message/content").asText());
                    int score = parsed.path("score").asInt(-1);
                    if (score < 0) {
                        return "JSON 파싱은 됐으나 score 필드가 없습니다.";
                    }
                    return "유사도 JSON 파싱 OK (score=" + score + ")";
                });
    }

    @FunctionalInterface
    private interface ResponseValidator {
        String validate(JsonNode root) throws Exception;
    }

    private OpenAiProbeStep postProbe(
            String name,
            String description,
            WithEvalProperties.OpenAi openai,
            String body,
            ResponseValidator validator) {
        long start = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(normalizeBaseUrl(openai.getBaseUrl()) + "/chat/completions"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", "Bearer " + openai.getApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long ms = Duration.ofNanos(System.nanoTime() - start).toMillis();
            int status = response.statusCode();

            if (status >= 300) {
                return failStep(name, description, status, ms, describeHttpError(openai, status, response.body()));
            }

            JsonNode root = objectMapper.readTree(response.body());
            String detail = validator.validate(root);
            return new OpenAiProbeStep(name, description, true, status, ms, detail);
        } catch (Exception ex) {
            long ms = Duration.ofNanos(System.nanoTime() - start).toMillis();
            return failStep(name, description, null, ms, ex.getMessage());
        }
    }

    private static OpenAiProbeStep failStep(
            String name, String description, Integer status, Long ms, String message) {
        return new OpenAiProbeStep(name, description, false, status, ms, message);
    }

    private String describeHttpError(WithEvalProperties.OpenAi openai, int status, String rawBody) {
        String message = abbreviate(rawBody, 500);
        try {
            JsonNode err = objectMapper.readTree(rawBody).path("error");
            if (!err.isMissingNode()) {
                message = err.path("message").asText(message);
                String code = err.path("code").asText();
                if ("model_not_found".equals(code) || status == 404) {
                    String configured = openai.getModel();
                    String apiModel = OpenAiModelResolver.forChatCompletions(configured);
                    StringBuilder sb = new StringBuilder();
                    sb.append("모델 '")
                            .append(apiModel)
                            .append("' 을(를) 찾을 수 없습니다 (HTTP ")
                            .append(status)
                            .append("). ")
                            .append(message);
                    if (OpenAiModelResolver.wasAliased(configured)) {
                        sb.append(" (OPENAI_JUDGE_MODEL=")
                                .append(configured)
                                .append(" → API ")
                                .append(apiModel)
                                .append(")");
                    }
                    sb.append(" — 계정에서 해당 모델 사용 가능 여부를 확인하세요.");
                    return sb.toString();
                }
            }
        } catch (Exception ignored) {
            // keep abbreviated body
        }
        return "HTTP " + status + " (model=" + openai.getModel() + "): " + message;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "https://api.openai.com/v1";
        }
        String trimmed = baseUrl.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    public static String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return "(미설정)";
        }
        String trimmed = apiKey.trim();
        if (trimmed.length() <= 8) {
            return "****";
        }
        return trimmed.substring(0, 4) + "…" + trimmed.substring(trimmed.length() - 4);
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= max ? oneLine : oneLine.substring(0, max) + "…";
    }

    private record Message(String role, String content) {}

    private record ResponseFormat(String type) {}

    private record ChatCompletionRequest(String model, List<Message> messages, ResponseFormat response_format) {}
}