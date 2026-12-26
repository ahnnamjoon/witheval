package kr.visitkorea.witheval.service;

import java.sql.Connection;
import java.util.EnumSet;
import javax.sql.DataSource;
import kr.visitkorea.witheval.domain.RunStatus;
import kr.visitkorea.witheval.config.WithEvalProperties;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.service.dto.ReadinessStatus;
import org.springframework.stereotype.Service;

@Service
public class ReadinessService {

    private static final EnumSet<RunStatus> ACTIVE_STATUSES = EnumSet.of(
            RunStatus.PENDING, RunStatus.RUNNING, RunStatus.COLLECTING, RunStatus.JUDGING);

    private final DataSource dataSource;
    private final EvaluationRunRepository runRepository;
    private final EvaluationService evaluationService;
    private final WithEvalProperties properties;

    public ReadinessService(
            DataSource dataSource,
            EvaluationRunRepository runRepository,
            EvaluationService evaluationService,
            WithEvalProperties properties) {
        this.dataSource = dataSource;
        this.runRepository = runRepository;
        this.evaluationService = evaluationService;
        this.properties = properties;
    }

    public ReadinessStatus check() {
        boolean databaseOk = pingDatabase();
        boolean evaluationInProgress = evaluationService.workerActiveRunId().isPresent();
        long activeRuns = evaluationInProgress
                ? 1L
                : runRepository.countByStatusIn(ACTIVE_STATUSES);

        boolean openAiConfigured = properties.getOpenai().isConfigured();

        if (!databaseOk) {
            return new ReadinessStatus(
                    false,
                    false,
                    openAiConfigured,
                    evaluationInProgress,
                    activeRuns,
                    "데이터베이스에 연결할 수 없습니다. Docker PostgreSQL과 애플리케이션을 확인하세요.");
        }

        String message = evaluationInProgress
                ? "서버에서 평가 워커가 실행 중입니다 (백그라운드 또는 브라우저)."
                : (activeRuns > 0
                        ? "DB에 미완료 Run이 "
                                + activeRuns
                                + "건 있으나 지금은 자동 실행 중이 아닙니다. 「이어서 실행」으로 진행하세요."
                        : openAiConfigured
                                ? "실행 가능합니다."
                                : "실행 가능합니다. (OpenAI 미설정 — Judge는 규칙 폴백)");
        return new ReadinessStatus(true, true, openAiConfigured, evaluationInProgress, activeRuns, message);
    }

    private boolean pingDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (Exception ex) {
            return false;
        }
    }
}