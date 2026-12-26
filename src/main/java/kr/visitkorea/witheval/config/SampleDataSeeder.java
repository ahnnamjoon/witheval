package kr.visitkorea.witheval.config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import kr.visitkorea.witheval.domain.TestCase;
import kr.visitkorea.witheval.domain.TestCaseSet;
import kr.visitkorea.witheval.repository.ChatTurnRepository;
import kr.visitkorea.witheval.repository.TestCaseRepository;
import kr.visitkorea.witheval.repository.TestCaseSetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class SampleDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(SampleDataSeeder.class);

    private final TestCaseSetRepository setRepository;
    private final TestCaseRepository caseRepository;
    private final ChatTurnRepository chatTurnRepository;

    SampleDataSeeder(
            TestCaseSetRepository setRepository,
            TestCaseRepository caseRepository,
            ChatTurnRepository chatTurnRepository) {
        this.setRepository = setRepository;
        this.caseRepository = caseRepository;
        this.chatTurnRepository = chatTurnRepository;
    }

    @Transactional
    public void seedAll() {
        ensureCatalogSet(
                DatalabTestCaseCatalog.SET_NAME,
                DatalabTestCaseCatalog.SET_DESCRIPTION,
                DatalabTestCaseCatalog::all,
                DatalabTestCaseCatalog.EXPECTED_CASE_COUNT,
                true);
        for (PriorityAxisTestCaseCatalog.AxisSetDefinition axisSet : PriorityAxisTestCaseCatalog.AXIS_SETS) {
            ensureCatalogSet(
                    axisSet.setName(),
                    axisSet.setDescription(),
                    () -> PriorityAxisTestCaseCatalog.forAxis(axisSet.axis()),
                    PriorityAxisTestCaseCatalog.CASES_PER_AXIS,
                    true,
                    false);
        }
        deactivateRetiredSets();
        ensureCatalogSet(
                CustomerInquiryTestCaseCatalog.SET_NAME,
                CustomerInquiryTestCaseCatalog.SET_DESCRIPTION,
                CustomerInquiryTestCaseCatalog::all,
                CustomerInquiryTestCaseCatalog.EXPECTED_CASE_COUNT,
                true,
                false);
    }

    private void deactivateRetiredSets() {
        String[] retired = {
            MenuGuidanceFullMenuTestCaseCatalog.SET_NAME,
            DataDownloadRegionPairTestCaseCatalog.SET_NAME,
            AmbiguousIntentTestCaseCatalog.SET_NAME,
            DatalabTestCaseCatalog.LEGACY_SET_NAME,
            DatalabTestCaseCatalog.LEGACY_SET_NAME_110,
            "데이터랩 AI 검색 평가 110건",
        };
        String[] retiredPriority100 = PriorityAxisTestCaseCatalog.RETIRED_100_CASE_SET_NAMES;
        String[] allRetired = new String[retired.length + retiredPriority100.length];
        System.arraycopy(retired, 0, allRetired, 0, retired.length);
        System.arraycopy(retiredPriority100, 0, allRetired, retired.length, retiredPriority100.length);
        retired = allRetired;
        for (String name : retired) {
            setRepository.findByName(name).ifPresent(set -> {
                if (set.isActive()) {
                    log.info("Deactivating retired test set '{}'", name);
                    set.setActive(false);
                    setRepository.save(set);
                }
            });
        }
    }


    private void ensureCatalogSet(
            String setName,
            String description,
            Supplier<List<DatalabTestCaseCatalog.Row>> rowsSupplier,
            int expectedCount,
            boolean requireReferenceAnswers) {
        ensureCatalogSet(setName, description, rowsSupplier, expectedCount, requireReferenceAnswers, true);
    }

    private void ensureCatalogSet(
            String setName,
            String description,
            Supplier<List<DatalabTestCaseCatalog.Row>> rowsSupplier,
            int expectedCount,
            boolean requireReferenceAnswers,
            boolean requireMenuMetadata) {
        List<DatalabTestCaseCatalog.Row> catalogRows = rowsSupplier.get();
        var existing = setRepository.findByName(setName);
        if (existing.isPresent()) {
            TestCaseSet set = existing.get();
            if (!set.isActive()) {
                log.info("Reactivating test set '{}'", setName);
                set.setActive(true);
                setRepository.save(set);
            }
            long count = caseRepository.countBySetIdAndActiveTrue(set.getId());
            long withReference = caseRepository.countBySetIdAndActiveTrueAndReferenceAnswerIsNotNull(set.getId());
            long withMenuMeta = caseRepository.countBySetIdAndActiveTrueAndDatalabMenuIsNotNull(set.getId());
            long withTabMeta = caseRepository.countBySetIdAndActiveTrueAndDatalabTabIsNotNull(set.getId());
            long withCardMeta = caseRepository.countBySetIdAndActiveTrueAndDatalabCardIsNotNull(set.getId());
            boolean descriptionOk = description.equals(set.getDescription());
            boolean referencesOk = !requireReferenceAnswers || withReference == expectedCount;
            boolean menuMetaOk =
                    !requireMenuMetadata
                            || (withMenuMeta == expectedCount
                                    && withTabMeta == expectedCount
                                    && withCardMeta == expectedCount);
            if (count == expectedCount && descriptionOk && referencesOk && menuMetaOk) {
                return;
            }
            log.warn(
                    "Test set '{}' reseeding (cases={}/{}, descriptionMatch={}, references={}/{}, menuMeta={}/{})",
                    setName,
                    count,
                    expectedCount,
                    descriptionOk,
                    withReference,
                    expectedCount,
                    withMenuMeta,
                    expectedCount);
            if (!description.equals(set.getDescription())) {
                set.setDescription(description);
                setRepository.save(set);
            }
            if (count == expectedCount) {
                if (descriptionOk) {
                    refreshCasesInPlace(set, catalogRows);
                } else {
                    chatTurnRepository.detachTestCasesBySetId(set.getId());
                    caseRepository.deleteAllBySetId(set.getId());
                    persistCases(set, catalogRows);
                }
                return;
            }
            chatTurnRepository.detachTestCasesBySetId(set.getId());
            caseRepository.deleteAllBySetId(set.getId());
            persistCases(set, catalogRows);
            return;
        }

        TestCaseSet set = new TestCaseSet();
        set.setName(setName);
        set.setDescription(description);
        set = setRepository.save(set);
        persistCases(set, catalogRows);
    }

    private void refreshCasesInPlace(TestCaseSet set, List<DatalabTestCaseCatalog.Row> rows) {
        List<TestCase> existing = caseRepository.findBySetIdAndActiveTrueOrderByIdAsc(set.getId());
        Map<String, DatalabTestCaseCatalog.Row> byQuestion = new HashMap<>();
        for (DatalabTestCaseCatalog.Row row : rows) {
            byQuestion.put(row.question(), row);
        }
        int updated = 0;
        for (TestCase tc : existing) {
            DatalabTestCaseCatalog.Row row = byQuestion.get(tc.getQuestion());
            if (row == null) {
                row = byQuestion.get(normalizeQuestionKey(tc.getQuestion()));
            }
            if (row == null) {
                log.warn("No catalog row for question in set '{}': {}", set.getName(), tc.getQuestion());
                continue;
            }
            applyCatalogRow(tc, row);
            caseRepository.save(tc);
            updated++;
        }
        log.info(
                "Refreshed {} / {} test cases (menu·tab·card·reference) in set '{}'",
                updated,
                existing.size(),
                set.getName());
    }

    private void persistCases(TestCaseSet set, List<DatalabTestCaseCatalog.Row> rows) {
        for (DatalabTestCaseCatalog.Row row : rows) {
            TestCase tc = new TestCase();
            tc.setSet(set);
            applyCatalogRow(tc, row);
            caseRepository.save(tc);
        }
        log.info(
                "Seeded {} test cases into set '{}'",
                caseRepository.countBySetIdAndActiveTrue(set.getId()),
                set.getName());
    }

    private static String normalizeQuestionKey(String question) {
        return question.replace("지역별 관광현황", "지역별 관광 현황");
    }

    private static void applyCatalogRow(TestCase tc, DatalabTestCaseCatalog.Row row) {
        tc.setCategory(row.category());
        tc.setQuestion(row.question());
        tc.setExpectedRegion(row.region());
        tc.setExpectedPeriod(row.period());
        tc.setExpectedMetric(row.metric());
        tc.setExpectedMenuHint(row.menuHint());
        tc.setJudgeContext(row.judgeContext());
        tc.setDatalabMenu(row.datalabMenu());
        tc.setDatalabTab(row.datalabTab());
        tc.setDatalabCard(row.datalabCard());
        tc.setReferenceAnswer(row.referenceAnswer());
    }
}