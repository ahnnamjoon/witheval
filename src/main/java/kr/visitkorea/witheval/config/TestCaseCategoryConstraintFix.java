package kr.visitkorea.witheval.config;

import java.util.Arrays;
import java.util.stream.Collectors;
import kr.visitkorea.witheval.domain.TestCaseCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate {@code ddl-auto: update}는 PostgreSQL CHECK 제약의 허용 enum 목록을 갱신하지 않습니다.
 * {@link TestCaseCategory}에 값이 추가되면 시드 전에 제약을 다시 맞춥니다.
 */
@Component
@Order(0)
class TestCaseCategoryConstraintFix implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TestCaseCategoryConstraintFix.class);

    private static final String CONSTRAINT = "test_cases_category_check";

    private final JdbcTemplate jdbcTemplate;

    TestCaseCategoryConstraintFix(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        align();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        align();
    }

    private void align() {
        try {
            String allowed = Arrays.stream(TestCaseCategory.values())
                    .map(c -> "'" + c.name() + "'")
                    .collect(Collectors.joining(", "));
            jdbcTemplate.execute("ALTER TABLE test_cases DROP CONSTRAINT IF EXISTS " + CONSTRAINT);
            jdbcTemplate.execute(
                    "ALTER TABLE test_cases ADD CONSTRAINT "
                            + CONSTRAINT
                            + " CHECK (category IN ("
                            + allowed
                            + "))");
            log.debug("Aligned PostgreSQL constraint {} for test_cases.category", CONSTRAINT);
        } catch (Exception ex) {
            log.error(
                    "test_cases category CHECK 제약을 맞추지 못했습니다. CUSTOMER_INQUIRY 시드·저장이 실패할 수 있습니다: {}",
                    ex.getMessage());
        }
    }
}