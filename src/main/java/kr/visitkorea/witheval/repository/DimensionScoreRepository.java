package kr.visitkorea.witheval.repository;

import java.util.Collection;
import java.util.List;
import kr.visitkorea.witheval.domain.DimensionScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DimensionScoreRepository extends JpaRepository<DimensionScore, Long> {

    List<DimensionScore> findByChatTurnIdOrderByIdAsc(Long chatTurnId);

    long countByChatTurn_Id(Long chatTurnId);

    List<DimensionScore> findByChatTurn_IdIn(Collection<Long> chatTurnIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from DimensionScore d where d.chatTurn.id = :chatTurnId")
    void deleteAllByChatTurnId(@Param("chatTurnId") Long chatTurnId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from DimensionScore d where d.chatTurn.run.id = :runId")
    void deleteAllByRunId(@Param("runId") Long runId);
}