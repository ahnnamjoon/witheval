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
        ensureCatalogSet(
                AmbiguousIntentTestCaseCatalog.SET_NAME,
                AmbiguousIntentTestCaseCatalog.SET_DESCRIPTION,
                AmbiguousIntentTestCaseCatalog::all,
                AmbiguousIntentTestCaseCatalog.EXPECTED_CASE_COUNT,
                true);
        ensureCatalogSet(
                MenuGuidanceFullMenuTestCaseCatalog.SET_NAME,
                MenuGuidanceFullMenuTestCaseCatalog.SET_DESCRIPTION,
                MenuGuidanceFullMenuTestCaseCatalog::all,
                MenuGuidanceFullMenuTestCaseCatalog.EXPECTED_CASE_COUNT,
                true);
        ensureCatalogSet(
                DataDownloadRegionPairTestCaseCatalog.SET_NAME,
                DataDownloadRegionPairTestCaseCatalog.SET_DESCRIPTION,
                DataDownloadRegionPairTestCaseCatalog::all,
                DataDownloadRegionPairTestCaseCatalog.EXPECTED_CASE_COUNT,
                true);
        refreshLegacyMainSetMenuMetadata();
    }

    private void refreshLegacyMainSetMenuMetadata() {
        setRepository.findByName(DatalabTestCaseCatalog.LEGACY_SET_NAME).ifPresent(legacy -> {
            List<TestCase> existing = caseRepository.findBySetIdAndActiveTrueOrderByIdAsc(legacy.getId());
            if (existing.isEmpty()) {
                return;
            }
            log.warn(
                    "Enriching menu·tab·card on legacy set '{}' ({} cases)",
                    legacy.getName(),
                    existing.size());
            int updated = 0;
            for (TestCase tc : existing) {
                DatalabTestCaseCatalog.Row enriched =
                        DatalabTestCaseReferenceEnricher.enrich(toCatalogRow(tc));
                tc.setExpectedMenuHint(enriched.menuHint());
                tc.setDatalabMenu(enriched.datalabMenu());
                tc.setDatalabTab(enriched.datalabTab());
                tc.setDatalabCard(enriched.datalabCard());
                tc.setReferenceAnswer(enriched.referenceAnswer());
                caseRepository.save(tc);
                updated++;
            }
            log.info("Enriched {} test cases in legacy set '{}'", updated, legacy.getName());
        });
    }

    private static DatalabTestCaseCatalog.Row toCatalogRow(TestCase tc) {
        return new DatalabTestCaseCatalog.Row(
                tc.getCategory(),
                tc.getQuestion(),
                tc.getExpectedRegion(),
                tc.getExpectedPeriod(),
                tc.getExpectedMetric(),
                tc.getExpectedMenuHint(),
                tc.getJudgeContext());
    }

    private void ensureCatalogSet(
            String setName,
            String description,
            Supplier<List<DatalabTestCaseCatalog.Row>> rowsSupplier,
            int expectedCount,
            boolean requireReferenceAnswers) {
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
                    !requireReferenceAnswers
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