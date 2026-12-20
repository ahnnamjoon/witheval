package kr.visitkorea.witheval.repository;

import java.util.List;
import java.util.Optional;
import kr.visitkorea.witheval.domain.TestCaseSet;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestCaseSetRepository extends JpaRepository<TestCaseSet, Long> {

    List<TestCaseSet> findByActiveTrueOrderByCreatedAtDesc();

    Optional<TestCaseSet> findByName(String name);
}