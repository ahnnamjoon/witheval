package kr.visitkorea.witheval.service;

import java.util.EnumSet;
import kr.visitkorea.witheval.domain.RunStatus;
import kr.visitkorea.witheval.domain.TestCaseSet;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TestCaseSetService {

    private static final EnumSet<RunStatus> IN_PROGRESS_STATUSES =
            EnumSet.of(RunStatus.PENDING, RunStatus.RUNNING, RunStatus.COLLECTING, RunStatus.JUDGING);

    private final TestCaseSetRepository setRepository;
    private final TestCaseRepository testCaseRepository;
    private final EvaluationRunRepository runRepository;

    public TestCaseSetService(
            TestCaseSetRepository setRepository,
            TestCaseRepository testCaseRepository,
            EvaluationRunRepository runRepository) {
        this.setRepository = setRepository;
        this.testCaseRepository = testCaseRepository;
        this.runRepository = runRepository;
    }

    public TestCaseSet requireActiveSet(Long setId) {
        TestCaseSet set = setRepository.findById(setId).orElseThrow();
        if (!set.isActive()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "질문 세트를 찾을 수 없습니다.");
        }
        return set;
    }

    public long countRunsForSet(Long setId) {
        return runRepository.countBySet_Id(setId);
    }

    public boolean hasInProgressRun(Long setId) {
        return runRepository
                .findFirstBySet_IdAndFinishedAtIsNullAndStatusInOrderByStartedAtDesc(setId, IN_PROGRESS_STATUSES)
                .isPresent();
    }

    /** 세트와 소속 활성 테스트케이스를 비활성화합니다. 평가 이력·채팅 턴은 유지됩니다. */
    @Transactional
    public void deactivateSet(Long setId) {
        TestCaseSet set = requireActiveSet(setId);
        if (hasInProgressRun(setId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "이 세트로 진행 중인 평가가 있습니다. 실행을 취소·완료한 뒤 삭제하세요.");
        }
        testCaseRepository.deactivateAllBySetId(setId);
        set.setActive(false);
        setRepository.save(set);
    }
}