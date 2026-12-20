package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import kr.visitkorea.witheval.config.WithEvalProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class DatalabPlaywrightLoginSmokeTest {

    @Autowired
    private WithEvalProperties properties;

    @Test
    void datalabLoginShowsMyPageAndLogoutOnPc() {
        assumeTrue(properties.getAuth().isConfigured(), "DATALAB_USERNAME/PASSWORD required");
        properties.getPlaywright().setHeadless(true);
        try (DatalabPlaywrightSession session = DatalabPlaywrightSession.open(properties)) {
            assertTrue(session.verifyLoginOnPc(), "PC 헤더에 마이페이지·로그아웃이 보여야 합니다");
        }
    }
}