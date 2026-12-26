package kr.visitkorea.witheval.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.List;
import kr.visitkorea.witheval.domain.ChatTurn;
import kr.visitkorea.witheval.domain.EvaluationRun;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.repository.ChatTurnRepository;
import kr.visitkorea.witheval.repository.DimensionScoreRepository;
import kr.visitkorea.witheval.repository.EvaluationRunRepository;
import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EvaluationTurnCompletionTest {

    @Mock
    private TestCaseSetRepository setRepository;
    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private EvaluationRunRepository runRepository;
    @Mock
    private ChatTurnRepository chatTurnRepository;
    @Mock
    private DimensionScoreRepository dimensionScoreRepository;
    @Mock
    private DatalabChatCollector collector;
    @Mock
    private OpenAiJudgeService judgeService;
    @Mock
    private QuestionIntentFulfillmentService questionIntentFulfillmentService;
    @Mock
    private EvaluationRunLocker runLocker;
    @Mock
    private EvaluationRunBackgroundService runBackgroundService;
    @Mock
    private EvaluationRunTx runTx;

    private EvaluationService evaluationService;

    @BeforeEach
    void setUp() {
        evaluationService =
                new EvaluationService(
                        setRepository,
                        testCaseRepository,
                        runRepository,
                        chatTurnRepository,
                        dimensionScoreRepository,
                        collector,
                        judgeService,
                        questionIntentFulfillmentService,
                        runLocker,
                        runBackgroundService,
                        runTx);
    }

    @Test
    void emptyShellTurnDoesNotCountAsCompleted() {
        EvaluationRun run = new EvaluationRun();
        ReflectionTestUtils.setField(run, "id", 1L);
        TestCase tc = new TestCase();
        ReflectionTestUtils.setField(tc, "id", 99L);

        ChatTurn shell = new ChatTurn();
        ReflectionTestUtils.setField(shell, "id", 100L);
        shell.setRun(run);
        shell.setTestCase(tc);
        shell.setQuestion("질문");

        when(chatTurnRepository.findByRunIdOrderByIdAsc(1L)).thenReturn(List.of(shell));

        assertTrue(evaluationService.hasIncompleteTurns(1L));
        assertEquals(0, evaluationService.countCompletedTurns(1L));
    }
}