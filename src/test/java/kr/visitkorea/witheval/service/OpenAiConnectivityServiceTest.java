package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.visitkorea.witheval.config.WithEvalProperties;
import org.junit.jupiter.api.Test;

class OpenAiConnectivityServiceTest {

    @Test
    void maskApiKey_hidesMiddle() {
        assertEquals("(미설정)", OpenAiConnectivityService.maskApiKey(""));
        assertEquals("sk-p…7abc", OpenAiConnectivityService.maskApiKey("sk-proj-xyz7abc"));
    }

    @Test
    void probe_withoutApiKey_failsConfigStep() {
        WithEvalProperties props = new WithEvalProperties();
        props.getOpenai().setApiKey("");
        OpenAiConnectivityService service = new OpenAiConnectivityService(props, new ObjectMapper());

        var report = service.probe();

        assertFalse(report.overallOk());
        assertEquals(1, report.steps().size());
        assertFalse(report.steps().get(0).ok());
    }
}