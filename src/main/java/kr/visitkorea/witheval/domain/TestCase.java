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
@Table(name = "test_cases")
public class TestCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "set_id")
    private TestCaseSet set;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TestCaseCategory category = TestCaseCategory.GENERAL;

    @Column(nullable = false, length = 2000)
    private String question;

    @Column(length = 2000)
    private String judgeContext;

    @Column(length = 120)
    private String expectedRegion;

    @Column(length = 120)
    private String expectedPeriod;

    @Column(length = 120)
    private String expectedMetric;

    @Column(length = 500)
    private String expectedMenuHint;

    @Column(length = 200)
    private String datalabMenu;

    @Column(length = 200)
    private String datalabTab;

    @Column(length = 200)
    private String datalabCard;

    @Column(columnDefinition = "TEXT")
    private String referenceAnswer;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() {
        return id;
    }

    public TestCaseSet getSet() {
        return set;
    }

    public void setSet(TestCaseSet set) {
        this.set = set;
    }

    public TestCaseCategory getCategory() {
        return category;
    }

    public void setCategory(TestCaseCategory category) {
        this.category = category;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getJudgeContext() {
        return judgeContext;
    }

    public void setJudgeContext(String judgeContext) {
        this.judgeContext = judgeContext;
    }

    public String getExpectedRegion() {
        return expectedRegion;
    }

    public void setExpectedRegion(String expectedRegion) {
        this.expectedRegion = expectedRegion;
    }

    public String getExpectedPeriod() {
        return expectedPeriod;
    }

    public void setExpectedPeriod(String expectedPeriod) {
        this.expectedPeriod = expectedPeriod;
    }

    public String getExpectedMetric() {
        return expectedMetric;
    }

    public void setExpectedMetric(String expectedMetric) {
        this.expectedMetric = expectedMetric;
    }

    public String getExpectedMenuHint() {
        return expectedMenuHint;
    }

    public void setExpectedMenuHint(String expectedMenuHint) {
        this.expectedMenuHint = expectedMenuHint;
    }

    public String getDatalabMenu() {
        return datalabMenu;
    }

    public void setDatalabMenu(String datalabMenu) {
        this.datalabMenu = datalabMenu;
    }

    public String getDatalabTab() {
        return datalabTab;
    }

    public void setDatalabTab(String datalabTab) {
        this.datalabTab = datalabTab;
    }

    public String getDatalabCard() {
        return datalabCard;
    }

    public void setDatalabCard(String datalabCard) {
        this.datalabCard = datalabCard;
    }

    public String getReferenceAnswer() {
        return referenceAnswer;
    }

    public void setReferenceAnswer(String referenceAnswer) {
        this.referenceAnswer = referenceAnswer;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}