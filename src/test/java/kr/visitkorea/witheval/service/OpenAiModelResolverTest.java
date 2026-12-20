package kr.visitkorea.witheval.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OpenAiModelResolverTest {

    @Test
    void mapsCursorLunaDisplayNameToApiId() {
        assertThat(OpenAiModelResolver.forChatCompletions("gpt-5-luna")).isEqualTo("gpt-5.6-luna");
        assertThat(OpenAiModelResolver.wasAliased("gpt-5-luna")).isTrue();
    }

    @Test
    void leavesOfficialIdUnchanged() {
        assertThat(OpenAiModelResolver.forChatCompletions("gpt-5.6-luna")).isEqualTo("gpt-5.6-luna");
        assertThat(OpenAiModelResolver.wasAliased("gpt-5.6-luna")).isFalse();
    }
}