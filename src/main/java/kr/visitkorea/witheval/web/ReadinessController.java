package kr.visitkorea.witheval.web;

import kr.visitkorea.witheval.service.ReadinessService;
import kr.visitkorea.witheval.service.dto.ReadinessStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ReadinessController {

    private final ReadinessService readinessService;

    public ReadinessController(ReadinessService readinessService) {
        this.readinessService = readinessService;
    }

    @GetMapping("/readiness")
    public ReadinessStatus readiness() {
        return readinessService.check();
    }
}