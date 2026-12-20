package kr.visitkorea.witheval.repository;

import java.util.List;
import kr.visitkorea.witheval.domain.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestCaseRepository extends JpaRepository<TestCase, Long> {

    List<TestCase> findBySetIdAndActiveTrueOrderByIdAsc(Long setId);

    long countBySetIdAndActiveTrue(Long setId);

    long countBySetIdAndActiveTrueAndReferenceAnswerIsNotNull(Long setId);

    long countBySetIdAndActiveTrueAndDatalabMenuIsNotNull(Long setId);

    long countBySetIdAndActiveTrueAndDatalabTabIsNotNull(Long setId);

    long countBySetIdAndActiveTrueAndDatalabCardIsNotNull(Long setId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TestCase t where t.set.id = :setId")
    void deleteAllBySetId(@Param("setId") Long setId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update TestCase t set t.active = false where t.set.id = :setId and t.active = true")
    int deactivateAllBySetId(@Param("setId") Long setId);
}