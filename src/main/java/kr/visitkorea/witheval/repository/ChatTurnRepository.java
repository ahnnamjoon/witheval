package kr.visitkorea.witheval.repository;

import java.util.List;
import java.util.Optional;
import kr.visitkorea.witheval.domain.ChatTurn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatTurnRepository extends JpaRepository<ChatTurn, Long> {

    List<ChatTurn> findByRunIdOrderByIdAsc(Long runId);

    @Query(
            """
            SELECT t FROM ChatTurn t
            LEFT JOIN FETCH t.testCase
            WHERE t.run.id = :runId
            ORDER BY t.id ASC
            """)
    List<ChatTurn> findByRunIdWithTestCaseOrderByIdAsc(@Param("runId") Long runId);

    @Query(
            """
            SELECT t FROM ChatTurn t
            LEFT JOIN FETCH t.testCase
            LEFT JOIN FETCH t.run
            WHERE t.id = :id
            """)
    Optional<ChatTurn> findByIdWithTestCaseAndRun(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ChatTurn t where t.run.id = :runId")
    void deleteAllByRunId(@Param("runId") Long runId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ChatTurn t set t.testCase = null where t.testCase.set.id = :setId")
    void detachTestCasesBySetId(@Param("setId") Long setId);
}