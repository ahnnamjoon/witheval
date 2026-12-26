package kr.visitkorea.witheval.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate {@code ddl-auto: update}가 반영되기 전에 앱이 떠 있으면 신규 컬럼이 없어 Run 조회가 500이 납니다.
 */
@Component
class EvaluationRunDatalabFeedbackColumnFix {

    private static final Logger log = LoggerFactory.getLogger(EvaluationRunDatalabFeedbackColumnFix.class);

    private final JdbcTemplate jdbcTemplate;

    EvaluationRunDatalabFeedbackColumnFix(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureDatalabFeedbackColumn() {
        try {
            jdbcTemplate.execute(
                    """
                    ALTER TABLE evaluation_runs
                    ADD COLUMN IF NOT EXISTS datalab_chat_feedback_enabled boolean NOT NULL DEFAULT true
                    """);
            jdbcTemplate.execute(
                    """
                    ALTER TABLE evaluation_runs
                    ADD COLUMN IF NOT EXISTS awaiting_feedback_turn_id bigint
                    """);
            jdbcTemplate.execute(
                    """
                    ALTER TABLE chat_turns
                    ADD COLUMN IF NOT EXISTS datalab_feedback_target boolean
                    """);
            log.debug("Ensured datalab feedback selection columns");
        } catch (Exception ex) {
            log.error(
                    "evaluation_runs.datalab_chat_feedback_enabled 컬럼을 맞추지 못했습니다: {}",
                    ex.getMessage());
        }
    }
}