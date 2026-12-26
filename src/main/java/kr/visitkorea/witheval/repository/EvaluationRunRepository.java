package kr.visitkorea.witheval.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import kr.visitkorea.witheval.domain.EvaluationRun;
import kr.visitkorea.witheval.domain.RunStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EvaluationRunRepository extends JpaRepository<EvaluationRun, Long> {

    List<EvaluationRun> findTop50ByOrderByStartedAtDesc();

    @Query(
            """
            SELECT DISTINCT r FROM EvaluationRun r
            WHERE EXISTS (SELECT 1 FROM ChatTurn t WHERE t.run = r)
            ORDER BY r.startedAt DESC
            """)
    List<EvaluationRun> findRecentWithTurns(Pageable pageable);

    long countByStatusIn(Collection<RunStatus> statuses);

    long countBySet_Id(Long setId);

    Optional<EvaluationRun> findFirstBySet_IdAndFinishedAtIsNullAndStatusInOrderByStartedAtDesc(
            Long setId, Collection<RunStatus> statuses);

    Optional<EvaluationRun> findFirstByFinishedAtIsNullAndStatusInOrderByStartedAtDesc(
            Collection<RunStatus> statuses);

    /** 엔티티 merge 대신 단일 UPDATE — 취소 시 백그라운드 단계와의 동시 갱신 충돌을 줄입니다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            UPDATE EvaluationRun r
            SET r.status = :cancelled,
                r.finishedAt = :finishedAt,
                r.errorMessage = :message
            WHERE r.id = :runId
              AND r.status NOT IN :terminalStatuses
            """)
    int markCancelledIfActive(
            @Param("runId") Long runId,
            @Param("cancelled") RunStatus cancelled,
            @Param("finishedAt") Instant finishedAt,
            @Param("message") String message,
            @Param("terminalStatuses") Collection<RunStatus> terminalStatuses);

    /** 재기동 등으로 끊긴 COLLECTING/JUDGING 상태를 이어 실행 가능한 RUNNING 으로 되돌립니다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            UPDATE EvaluationRun r
            SET r.status = :running
            WHERE r.finishedAt IS NULL
              AND r.status IN :midStepStatuses
            """)
    int resetStaleMidStepStatuses(
            @Param("running") RunStatus running,
            @Param("midStepStatuses") Collection<RunStatus> midStepStatuses);
}