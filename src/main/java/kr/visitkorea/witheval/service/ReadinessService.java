package kr.visitkorea.witheval.service;

import java.sql.Connection;
import java.util.EnumSet;
import javax.sql.DataSource;
import kr.visitkorea.witheval.domain.RunStatus;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.service.dto.ReadinessStatus;
import org.springframework.stereotype.Service;

@Service
public class ReadinessService {

    private static final EnumSet<RunStatus> ACTIVE_STATUSES = EnumSet.of(
            RunStatus.PENDING, RunStatus.RUNNING, RunStatus.COLLECTING, RunStatus.JUDGING);

    private final DataSource dataSource;
    private final EvaluationRunRepository runRepository;

    public ReadinessService(DataSource dataSource, EvaluationRunRepository runRepository) {
        this.dataSource = dataSource;
        this.runRepository = runRepository;
    }

    public ReadinessStatus check() {
        boolean databaseOk = pingDatabase();
        long activeRuns = runRepository.countByStatusIn(ACTIVE_STATUSES);
        boolean evaluationInProgress = activeRuns > 0;

        if (!databaseOk) {
            return new ReadinessStatus(
                    false,
                    false,
                    evaluationInProgress,
                    activeRuns,
                    "데이터베이스에 연결할 수 없습니다. Docker PostgreSQL과 애플리케이션을 확인하세요.");
        }

        return new ReadinessStatus(
                true,
                true,
                evaluationInProgress,
                activeRuns,
                evaluationInProgress
                        ? "진행 중인 평가가 " + activeRuns + "건 있습니다."
                        : "실행 가능합니다.");
    }

    private boolean pingDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (Exception ex) {
            return false;
        }
    }
}