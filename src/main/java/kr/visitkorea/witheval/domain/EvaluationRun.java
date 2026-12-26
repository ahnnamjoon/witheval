package kr.visitkorea.witheval.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "evaluation_runs")
public class EvaluationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "set_id")
    private TestCaseSet set;

    @Column(nullable = false, length = 120)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private RunStatus status = RunStatus.PENDING;

    @Column(length = 2000)
    private String errorMessage;

    @Column(nullable = false, updatable = false)
    private Instant startedAt = Instant.now();

    private Instant finishedAt;

    /** Turn마다 데이터랩 채팅 UI에 👍/👎·피드백 문구를 자동 제출할지 */
    @Column(nullable = false)
    private boolean datalabChatFeedbackEnabled = true;

    /** 피드백 대상 선택 대기 중인 턴 (브라우저는 해당 답변 화면에 유지) */
    @Column(name = "awaiting_feedback_turn_id")
    private Long awaitingFeedbackTurnId;

    public Long getId() {
        return id;
    }

    public TestCaseSet getSet() {
        return set;
    }

    public void setSet(TestCaseSet set) {
        this.set = set;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public RunStatus getStatus() {
        return status;
    }

    public void setStatus(RunStatus status) {
        this.status = status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public boolean isDatalabChatFeedbackEnabled() {
        return datalabChatFeedbackEnabled;
    }

    public void setDatalabChatFeedbackEnabled(boolean datalabChatFeedbackEnabled) {
        this.datalabChatFeedbackEnabled = datalabChatFeedbackEnabled;
    }

    public Long getAwaitingFeedbackTurnId() {
        return awaitingFeedbackTurnId;
    }

    public void setAwaitingFeedbackTurnId(Long awaitingFeedbackTurnId) {
        this.awaitingFeedbackTurnId = awaitingFeedbackTurnId;
    }
}