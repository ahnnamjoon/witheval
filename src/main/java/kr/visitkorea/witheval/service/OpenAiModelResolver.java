package kr.visitkorea.witheval.service;

import java.util.Locale;
import java.util.Map;

/** Judge·유사도 LLM 호출 시 .env 모델명을 OpenAI Chat Completions API ID로 맞춥니다. */
public final class OpenAiModelResolver {

    private OpenAiModelResolver() {}

  /** Cursor IDE 표시명 등 → api.openai.com 공식 model 필드값 */
    private static final Map<String, String> API_ALIASES =
            Map.of(
                    "gpt-5-luna", "gpt-5.6-luna",
                    "gpt-5.6-luna", "gpt-5.6-luna");

    public static String forChatCompletions(String configuredModel) {
        if (configuredModel == null || configuredModel.isBlank()) {
            return "gpt-4o-mini";
        }
        String key = configuredModel.trim().toLowerCase(Locale.ROOT);
        return API_ALIASES.getOrDefault(key, configuredModel.trim());
    }

    public static boolean wasAliased(String configuredModel) {
        if (configuredModel == null || configuredModel.isBlank()) {
            return false;
        }
        String resolved = forChatCompletions(configuredModel);
        return !configuredModel.trim().equals(resolved);
    }
}