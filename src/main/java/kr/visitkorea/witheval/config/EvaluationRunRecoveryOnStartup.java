package kr.visitkorea.witheval.config;

import java.util.EnumSet;
import kr.visitkorea.witheval.domain.RunStatus;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 프로세스 재기동 후 DB 에만 남은 COLLECTING/JUDGING 을 RUNNING 으로 정리합니다. */
@Component
class EvaluationRunRecoveryOnStartup {

    private static final Logger log = LoggerFactory.getLogger(EvaluationRunRecoveryOnStartup.class);

    private static final EnumSet<RunStatus> MID_STEP =
            EnumSet.of(RunStatus.COLLECTING, RunStatus.JUDGING);

    private final EvaluationRunRepository runRepository;

    EvaluationRunRecoveryOnStartup(EvaluationRunRepository runRepository) {
        this.runRepository = runRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void recoverStaleRuns() {
        int updated = runRepository.resetStaleMidStepStatuses(RunStatus.RUNNING, MID_STEP);
        if (updated > 0) {
            log.warn(
                    "Recovered {} evaluation run(s) from COLLECTING/JUDGING to RUNNING after JVM restart",
                    updated);
        }
    }
}