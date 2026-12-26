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
@Table(name = "chat_turns")
public class ChatTurn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "run_id")
    private EvaluationRun run;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "test_case_id")
    private TestCase testCase;

    @Column(nullable = false, length = 2000)
    private String question;

    @Column(columnDefinition = "TEXT")
    private String answer;

    private Long latencyMs;

    @Column(nullable = false, updatable = false)
    private Instant askedAt = Instant.now();

    private Instant answeredAt;

    @Column(length = 2000)
    private String collectionError;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private DatalabChatFeedbackStatus datalabFeedbackStatus;

    /** 데이터랩에 입력·전송한(또는 시도한) 피드백 문구 */
    @Column(length = 1000)
    private String datalabFeedbackText;

    /** 스킵·실패 사유, 유사도 등 보조 설명 */
    @Column(length = 500)
    private String datalabFeedbackDetail;

    private Instant datalabFeedbackAt;

    /** 이 턴을 데이터랩 피드백 대상으로 할지 (null=미결정·해당 없음) */
    @Column(name = "datalab_feedback_target")
    private Boolean datalabFeedbackTarget;

    public Long getId() {
        return id;
    }

    public EvaluationRun getRun() {
        return run;
    }

    public void setRun(EvaluationRun run) {
        this.run = run;
    }

    public TestCase getTestCase() {
        return testCase;
    }

    public void setTestCase(TestCase testCase) {
        this.testCase = testCase;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public Long getLatencyMs() {
        return latencyMs;
    }

    public void setLatencyMs(Long latencyMs) {
        this.latencyMs = latencyMs;
    }

    public Instant getAskedAt() {
        return askedAt;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }

    public void setAnsweredAt(Instant answeredAt) {
        this.answeredAt = answeredAt;
    }

    public String getCollectionError() {
        return collectionError;
    }

    public void setCollectionError(String collectionError) {
        this.collectionError = collectionError;
    }

    public DatalabChatFeedbackStatus getDatalabFeedbackStatus() {
        return datalabFeedbackStatus;
    }

    public void setDatalabFeedbackStatus(DatalabChatFeedbackStatus datalabFeedbackStatus) {
        this.datalabFeedbackStatus = datalabFeedbackStatus;
    }

    public String getDatalabFeedbackText() {
        return datalabFeedbackText;
    }

    public void setDatalabFeedbackText(String datalabFeedbackText) {
        this.datalabFeedbackText = datalabFeedbackText;
    }

    public String getDatalabFeedbackDetail() {
        return datalabFeedbackDetail;
    }

    public void setDatalabFeedbackDetail(String datalabFeedbackDetail) {
        this.datalabFeedbackDetail = datalabFeedbackDetail;
    }

    public Instant getDatalabFeedbackAt() {
        return datalabFeedbackAt;
    }

    public void setDatalabFeedbackAt(Instant datalabFeedbackAt) {
        this.datalabFeedbackAt = datalabFeedbackAt;
    }

    public Boolean getDatalabFeedbackTarget() {
        return datalabFeedbackTarget;
    }

    public void setDatalabFeedbackTarget(Boolean datalabFeedbackTarget) {
        this.datalabFeedbackTarget = datalabFeedbackTarget;
    }
}