package kr.visitkorea.witheval.config;

import java.util.Arrays;
import java.util.stream.Collectors;
import kr.visitkorea.witheval.domain.RunStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate {@code ddl-auto: update}는 PostgreSQL CHECK 제약의 허용 값 목록을 갱신하지 않습니다.
 * {@link RunStatus#CANCELLED} 추가 후에도 예전 제약이 남으면 취소 UPDATE가 500을 냅니다.
 */
@Component
class EvaluationRunStatusConstraintFix {

    private static final Logger log = LoggerFactory.getLogger(EvaluationRunStatusConstraintFix.class);

    private static final String CONSTRAINT = "evaluation_runs_status_check";

    private final JdbcTemplate jdbcTemplate;

    EvaluationRunStatusConstraintFix(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alignEvaluationRunStatusCheck() {
        try {
            String allowed = Arrays.stream(RunStatus.values())
                    .map(s -> "'" + s.name() + "'")
                    .collect(Collectors.joining(", "));
            jdbcTemplate.execute("ALTER TABLE evaluation_runs DROP CONSTRAINT IF EXISTS " + CONSTRAINT);
            jdbcTemplate.execute(
                    "ALTER TABLE evaluation_runs ADD CONSTRAINT "
                            + CONSTRAINT
                            + " CHECK (status IN ("
                            + allowed
                            + "))");
            log.info("Aligned PostgreSQL constraint {} for evaluation_runs.status (includes CANCELLED)", CONSTRAINT);
        } catch (Exception ex) {
            log.error(
                    "evaluation_runs status CHECK 제약을 맞추지 못했습니다. 취소 시 DB 오류가 날 수 있습니다: {}",
                    ex.getMessage());
        }
    }
}