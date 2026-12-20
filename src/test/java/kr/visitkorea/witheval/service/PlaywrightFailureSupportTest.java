package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PlaywrightFailureSupportTest {

    @Test
    void detectsTargetClosedFromMessage() {
        var ex = new RuntimeException(
                "Error { message='Target page, context or browser has been closed' name='TargetClosedError' }");
        assertTrue(PlaywrightFailureSupport.isBrowserClosed(ex));
        assertTrue(PlaywrightFailureSupport.userFacingMessage(ex).contains("브라우저"));
    }
}