package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;
import com.ilucatero.springai.chat_cs_adv_rag.RagTestConfiguration;

import com.ilucatero.springai.chat_cs_adv_rag.config.RagChunkingConfiguration;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.util.function.Function;

@SpringBootTest(classes = RagTestConfiguration.class)
class KnowledgeRetrievalEvaluationTest {

    @Autowired
    @Qualifier("googleGenAiTextEmbedding")
    private EmbeddingModel embeddingModel;

    @Autowired
    private KnowledgeRelevanceService relevanceService;
    @Autowired
    private KnowledgeRerankingService rerankingService;
    @Autowired
    private KnowledgeService knowledgeService;

    private HybridKnowledgeSearchService hybridSearchService;
    private KnowledgeSearchService searchService;

    @BeforeEach
    void setUp() {
        var vectorStore = SimpleVectorStore.builder(embeddingModel).build();

        var ingestionService = new KnowledgeIngestionService(
                vectorStore,
                new PathMatchingResourcePatternResolver(),
                new RagChunkingConfiguration().tokenTextSplitter());

        ingestionService.ingestDocuments();

        // vector search service
        searchService = new KnowledgeSearchService(vectorStore);

        // keyword search service
        var resourceResolver = new PathMatchingResourcePatternResolver();
        var tokenTextSplitter = new RagChunkingConfiguration().tokenTextSplitter();
        var keywordSearchService = new KnowledgeKeywordSearchService(resourceResolver, tokenTextSplitter);
        keywordSearchService.rebuildIndex();

        // hybrid search service
        hybridSearchService = new HybridKnowledgeSearchService(searchService, keywordSearchService);

    }

    record EvaluationCase(String question, String expectedSource) {
    }

    static Stream<EvaluationCase> evaluationCases() {
        return Stream.of(
                new EvaluationCase(
                        "How many days do customers have to return a product?",
                        "return-policy.md"),
                new EvaluationCase(
                        "What condition must a product be in to be returned?",
                        "return-policy.md"),
                new EvaluationCase(
                        "How long does standard delivery take?",
                        "delivery-policy.md"),
                new EvaluationCase(
                        "How can customers track their orders?",
                        "delivery-policy.md"),
                new EvaluationCase(
                        "How long does a refund take?",
                        "refund-policy.md"),
                new EvaluationCase(
                        "Where is the refund sent?",
                        "refund-policy.md"),
                new EvaluationCase(
                        "I received a damaged product. Can I return it?",
                        "return-policy.md"),
                new EvaluationCase(
                        "Can I send back an item I no longer want?",
                        "return-policy.md"),
                new EvaluationCase(
                        "When should I expect my money back?",
                        "refund-policy.md"),
                new EvaluationCase(
                        "My package is late. What should I do?",
                        "delivery-policy.md"),
                new EvaluationCase(
                        "Do you offer product exchanges?",
                        null),
                new EvaluationCase(
                        "Can I cancel an order after delivery?",
                        null),
                new EvaluationCase(
                        "Do you offer international shipping?",
                        null));
    }

    static Stream<EvaluationCase> evaluationCasesWithExpectedSource() {
        return evaluationCases()
                .filter(evaluationCase -> evaluationCase.expectedSource() != null);
    }

    @ParameterizedTest
    @MethodSource("evaluationCasesWithExpectedSource")
    void shouldRetrieveExpectedDocument(EvaluationCase evaluationCase) {

        List<KnowledgeSearchResult> results = searchService.search(evaluationCase.question());

        assertThat(results)
                .extracting(result -> result.document().getMetadata().get("source"))
                .contains(evaluationCase.expectedSource());
    }

    @Test
    void shouldEvaluateQuestionsWithoutRelevantDocuments() {

        var questions = List.of(
                "Do you offer product exchanges?",
                "Can I cancel an order after delivery?",
                "Do you offer international shipping?");

        for (var question : questions) {
            var results = searchService.search(question);

            System.out.println("\nQuestion: " + question);

            results.forEach(result -> System.out.printf(
                    "Source: %s | Score: %.4f%n",
                    result.document().getMetadata().get("source"),
                    result.score()));

            var relevantResults = results.stream()
                    .filter(result -> relevanceService.isRelevant(question, result.document().getText()))
                    .toList();

            assertThat(relevantResults)
                    .as("No relevant document should be found for: %s", question)
                    .isEmpty();
        }
    }

    @SuppressWarnings("null")
    @Test
    void shouldEvaluateRelevantDocumentScores() {

        var cases = evaluationCasesWithExpectedSource().toList();

        for (var evaluationCase : cases) {

            var results = searchService.search(evaluationCase.question());

            var expectedResult = results.stream()
                    .filter(result -> evaluationCase.expectedSource()
                            .equals(result.document().getMetadata().get("source")))
                    .findFirst();

            System.out.printf(
                    "Question: %s | Expected document: %s | Score: %.4f%n",
                    evaluationCase.question(),
                    evaluationCase.expectedSource(),
                    expectedResult.map(KnowledgeSearchResult::score).orElse(0.0));

            assertThat(expectedResult)
                    .as("Expected document: %s", evaluationCase.expectedSource())
                    .isPresent();

            assertThat(expectedResult.get().score())
                    .as("Score for %s", evaluationCase.expectedSource())
                    .isGreaterThanOrEqualTo(0.60);
        }

    }

    @Test
    void shouldCalculateRecallAt3() {

        var cases = evaluationCases()
                .filter(evaluationCase -> evaluationCase.expectedSource() != null)
                .toList();

        long successfulRetrievals = cases.stream()
                .filter(evaluationCase -> {
                    var results = searchService.search(evaluationCase.question());

                    return results.stream()
                            .anyMatch(result -> evaluationCase.expectedSource()
                                    .equals(result.document().getMetadata().get("source")));
                })
                .count();

        double recallAt3 = (double) successfulRetrievals / cases.size();

        System.out.printf(
                "Recall@3: %.2f%% (%d/%d)%n",
                recallAt3 * 100,
                successfulRetrievals,
                cases.size());
        System.out.printf("Number of evaluated questions: %d%n", cases.size());

        assertThat(recallAt3)
                .as("Recall@3 should be at least 80%%")
                .isGreaterThanOrEqualTo(0.90);
    }

    @Test
    void shouldCalculateMeanReciprocalRank() {

        var cases = evaluationCases()
                .filter(evaluationCase -> evaluationCase.expectedSource() != null)
                .toList();

        double totalReciprocalRank = 0.0;

        for (var evaluationCase : cases) {

            var results = searchService.search(evaluationCase.question());

            int rank = -1;

            for (int i = 0; i < results.size(); i++) {
                var source = results.get(i).document()
                        .getMetadata().get("source");

                if (evaluationCase.expectedSource().equals(source)) {
                    rank = i + 1;
                    break;
                }
            }

            if (rank > 0) {
                totalReciprocalRank += 1.0 / rank;
            }
        }

        double mrr = totalReciprocalRank / cases.size();

        System.out.printf(
                "MRR: %.2f%% (%.2f/%d)%n",
                mrr * 100,
                totalReciprocalRank,
                cases.size());

        System.out.printf("Number of evaluated questions: %d%n", cases.size());

        assertThat(mrr)
                .as("MRR should be at least 0.80")
                .isGreaterThanOrEqualTo(0.80);
    }

    @Test
    void shouldCompareRetrievalStrategies() {

        var vectorMetrics = calculateMetrics(searchService::search);
        var hybridMetrics = calculateMetrics(hybridSearchService::search);
        var rerankedMetrics = calculateMetrics(
                question -> rerankingService.rerank(question, hybridSearchService.search(question)));

        for (var evaluationCase : evaluationCasesWithExpectedSource().toList()) {

            var hybrid = hybridSearchService.search(evaluationCase.question());
            var reranked = rerankingService.rerank(evaluationCase.question(), hybrid);

            System.out.println("\nQuestion: " + evaluationCase.question());
            System.out.println("Expected: " + evaluationCase.expectedSource());

            System.out.println("Hybrid:");
            hybrid.forEach(r -> System.out.println(r.document().getMetadata().get("source") + " | " + r.score()));

            System.out.println("Reranked:");
            reranked.forEach(r -> System.out.println(r.document().getMetadata().get("source") + " | " + r.score()));
        }

        System.out.println("\n===== RETRIEVAL COMPARISON =====");

        System.out.printf(
                "Vector Search      | Recall@3: %.2f%% | MRR: %.2f%%%n",
                vectorMetrics.recallAt3() * 100,
                vectorMetrics.mrr() * 100);

        System.out.printf(
                "Hybrid Search      | Recall@3: %.2f%% | MRR: %.2f%%%n",
                hybridMetrics.recallAt3() * 100,
                hybridMetrics.mrr() * 100);

        System.out.printf(
                "Hybrid + Reranking | Recall@3: %.2f%% | MRR: %.2f%%%n",
                rerankedMetrics.recallAt3() * 100,
                rerankedMetrics.mrr() * 100);

        assertThat(vectorMetrics.recallAt3())
                .as("Vector Search Recall@3")
                .isEqualTo(1.0);

        assertThat(vectorMetrics.mrr())
                .as("Vector Search MRR")
                .isEqualTo(1.0);

        assertThat(hybridMetrics.recallAt3())
                .as("Hybrid Search Recall@3")
                .isEqualTo(1.0);

        assertThat(hybridMetrics.mrr())
                .as("Hybrid Search MRR")
                .isEqualTo(1.0);

        assertThat(rerankedMetrics.recallAt3())
                .as("Hybrid + Reranking Recall@3")
                .isEqualTo(1.0);

        assertThat(rerankedMetrics.mrr())
                .as("Hybrid + Reranking MRR")
                .isEqualTo(1.0);
    }

    @Test
    void shouldCompareRetrievalLatency() {

        var vectorLatency = measureLatency(searchService::search);

        var hybridLatency = measureLatency(hybridSearchService::search);

        var rerankingLatency = measureLatency(
                question -> rerankingService.rerank(question, hybridSearchService.search(question)));

        System.out.println("\n===== RETRIEVAL LATENCY =====");

        printLatency("Vector Search", vectorLatency);
        printLatency("Hybrid Search", hybridLatency);
        printLatency("Hybrid + Reranking", rerankingLatency);

        assertValidLatency(vectorLatency);
        assertValidLatency(hybridLatency);
        assertValidLatency(rerankingLatency);
    }

    private void assertValidLatency(RetrievalLatency latency) {

        assertThat(latency.averageMs()).isPositive();
        assertThat(latency.minMs()).isPositive();
        assertThat(latency.maxMs()).isPositive();

        assertThat(latency.minMs())
                .isLessThanOrEqualTo(latency.averageMs());

        assertThat(latency.averageMs())
                .isLessThanOrEqualTo(latency.maxMs());
    }

    private void printLatency(String name, RetrievalLatency latency) {

        System.out.printf(
                "%-20s | Avg: %.2f ms | Min: %.2f ms | Max: %.2f ms%n",
                name,
                latency.averageMs(),
                latency.minMs(),
                latency.maxMs());
    }

    @Test
    void shouldMeasureRerankingLlmCalls() {

        var question = "How many days do customers have to return a product?";

        // ========================================
        // 1. CACHE FROID
        // ========================================

        rerankingService.clearCache();
        rerankingService.resetMetrics();

        var candidates = hybridSearchService.search(question);

        rerankingService.rerank(question, candidates);

        // Capturer les métriques AVANT le reset
        long coldCalls = rerankingService.getLlmCallCount();
        long coldCacheHits = rerankingService.getCacheHitCount();
        long coldInputTokens = rerankingService.getInputTokenCount();
        long coldOutputTokens = rerankingService.getOutputTokenCount();

        double estimatedCost = calculateEstimatedCost(coldInputTokens, coldOutputTokens);
        System.out.printf("Estimated cost: $%.8f%n", estimatedCost);

        // ========================================
        // 2. CACHE CHAUD
        // ========================================

        rerankingService.resetMetrics();

        rerankingService.rerank(question, candidates);

        long warmCalls = rerankingService.getLlmCallCount();
        long warmCacheHits = rerankingService.getCacheHitCount();
        long warmInputTokens = rerankingService.getInputTokenCount();
        long warmOutputTokens = rerankingService.getOutputTokenCount();

        // ========================================
        // 3. AFFICHAGE DES RESULTATS
        // ========================================

        System.out.println("\n===== RERANKING LLM CALLS =====");

        System.out.println("Cold cache | LLM calls: " + coldCalls
                + " | Cache hits: " + coldCacheHits);

        System.out.println("Warm cache | LLM calls: " + warmCalls
                + " | Cache hits: " + warmCacheHits);

        System.out.println("\n===== TOKEN USAGE =====");

        System.out.println("Cold cache | Input tokens: " + coldInputTokens
                + " | Output tokens: " + coldOutputTokens
                + " | Total: " + (coldInputTokens + coldOutputTokens));

        System.out.println("Warm cache | Input tokens: " + warmInputTokens
                + " | Output tokens: " + warmOutputTokens
                + " | Total: " + (warmInputTokens + warmOutputTokens));

        // ========================================
        // 4. ASSERTIONS
        // ========================================

        assertThat(coldCalls).isEqualTo(candidates.size());
        assertThat(coldCacheHits).isZero();

        assertThat(coldInputTokens).isPositive();
        assertThat(coldOutputTokens).isPositive();

        assertThat(warmCalls).isZero();
        assertThat(warmCacheHits).isEqualTo(candidates.size());

        assertThat(warmInputTokens).isZero();
        assertThat(warmOutputTokens).isZero();
    }

    @Test
    void shouldMeasureRerankingCostOnBenchmark() {

        rerankingService.clearCache();
        rerankingService.resetMetrics();

        var cases = evaluationCasesWithExpectedSource()
                .limit(2)
                .toList();

        for (var evaluationCase : cases) {
            var candidates = hybridSearchService.search(evaluationCase.question());

            rerankingService.rerank(evaluationCase.question(), candidates);
        }

        long llmCalls = rerankingService.getLlmCallCount();
        long cacheHits = rerankingService.getCacheHitCount();
        long inputTokens = rerankingService.getInputTokenCount();
        long outputTokens = rerankingService.getOutputTokenCount();

        double estimatedCost = calculateEstimatedCost(inputTokens, outputTokens);

        System.out.println("\n===== RERANKING COST BENCHMARK =====");
        System.out.println("Questions: " + cases.size());
        System.out.println("LLM calls: " + llmCalls);
        System.out.println("Cache hits: " + cacheHits);
        System.out.println("Input tokens: " + inputTokens);
        System.out.println("Output tokens: " + outputTokens);
        System.out.println("Total tokens: " + (inputTokens + outputTokens));

        System.out.printf("Estimated cost: $%.8f%n", estimatedCost);

        assertThat(llmCalls).isPositive();
        assertThat(inputTokens).isPositive();
        assertThat(estimatedCost).isPositive();
    }

    record RetrievalMetrics(double recallAt3, double mrr) {
    }

    private RetrievalMetrics calculateMetrics(Function<String, List<KnowledgeSearchResult>> searchFunction) {

        var cases = evaluationCasesWithExpectedSource().toList();

        int successfulRetrievals = 0;
        double totalReciprocalRank = 0;

        for (var evaluationCase : cases) {

            int rank = -1;

            var results = searchFunction.apply(evaluationCase.question());
            for (int i = 0; i < Math.min(3, results.size()); i++) {
                var source = results.get(i).document().getMetadata().get("source");
                if (evaluationCase.expectedSource().equals(source)) {
                    rank = i + 1;
                    break;
                }
            }

            if (rank > 0) {
                successfulRetrievals++;
                totalReciprocalRank += 1.0 / rank;
            }
        }

        return new RetrievalMetrics(
                (double) successfulRetrievals / cases.size(),
                totalReciprocalRank / cases.size());
    }

    @Test
    void shouldMeasureConditionalRerankingBenchmark() {

        rerankingService.clearCache();
        rerankingService.resetMetrics();

        var cases = evaluationCasesWithExpectedSource()
                .limit(2)
                .toList();

        int rerankingTriggered = 0;
        int rerankingSkipped = 0;

        long totalDurationNanos = 0;

        relevanceService.resetMetrics();

        for (var evaluationCase : cases) {

            long callsBefore = rerankingService.getLlmCallCount();
            long hitsBefore = rerankingService.getCacheHitCount();

            long start = System.nanoTime();

            knowledgeService.retrieveContext(evaluationCase.question());

            long duration = System.nanoTime() - start;
            totalDurationNanos += duration;

            long callsAfter = rerankingService.getLlmCallCount();
            long hitsAfter = rerankingService.getCacheHitCount();

            boolean rerankingExecuted = callsAfter > callsBefore || hitsAfter > hitsBefore;

            if (rerankingExecuted) {
                rerankingTriggered++;
            } else {
                rerankingSkipped++;
            }

            System.out.printf(
                    "Question: %s | Reranking: %s | Latency: %.2f ms%n",
                    evaluationCase.question(),
                    rerankingExecuted ? "TRIGGERED" : "SKIPPED",
                    duration / 1_000_000.0);
        }

        long relevanceCalls = relevanceService.getLlmCallCount();
        long relevanceInputTokens = relevanceService.getInputTokenCount();
        long relevanceOutputTokens = relevanceService.getOutputTokenCount();
        double relevanceDurationMs = relevanceService.getTotalDurationNanos() / 1_000_000.0;
        double relevanceCost = calculateEstimatedCost(relevanceInputTokens, relevanceOutputTokens);
        System.out.println("\n===== RELEVANCE FILTERING =====");
        System.out.println("LLM calls: " + relevanceCalls);
        System.out.println("Input tokens: " + relevanceInputTokens);
        System.out.println("Output tokens: " + relevanceOutputTokens);

        System.out.printf("Duration: %.2f ms%n", relevanceDurationMs);
        System.out.printf("Estimated cost: $%.8f%n", relevanceCost);

        long llmCalls = rerankingService.getLlmCallCount();
        long cacheHits = rerankingService.getCacheHitCount();
        long inputTokens = rerankingService.getInputTokenCount();
        long outputTokens = rerankingService.getOutputTokenCount();

        double estimatedCost = calculateEstimatedCost(
                inputTokens,
                outputTokens);

        double averageLatencyMs = totalDurationNanos / 1_000_000.0 / cases.size();

        System.out.println("\n===== CONDITIONAL RERANKING BENCHMARK =====");

        System.out.println("Questions: " + cases.size());
        System.out.println("Reranking triggered: " + rerankingTriggered);
        System.out.println("Reranking skipped: " + rerankingSkipped);
        System.out.println("LLM calls: " + llmCalls);
        System.out.println("Cache hits: " + cacheHits);

        System.out.println("Input tokens: " + inputTokens);
        System.out.println("Output tokens: " + outputTokens);

        System.out.printf("Estimated cost: $%.8f%n", estimatedCost);
        System.out.printf("Average latency: %.2f ms%n", averageLatencyMs);

        assertThat(rerankingTriggered + rerankingSkipped)
                .isEqualTo(cases.size());

        assertThat(llmCalls).isGreaterThanOrEqualTo(0);
        assertThat(inputTokens).isGreaterThanOrEqualTo(0);
        assertThat(outputTokens).isGreaterThanOrEqualTo(0);

        assertThat(averageLatencyMs).isPositive();
        assertThat(estimatedCost).isGreaterThanOrEqualTo(0);
    }

    record RetrievalLatency(double averageMs, double minMs, double maxMs) {
    }

    private RetrievalLatency measureLatency(Function<String, List<KnowledgeSearchResult>> searchFunction) {

        var durations = new ArrayList<Long>();

        var cases = evaluationCasesWithExpectedSource()
                .limit(2)
                .toList();
        for (var evaluationCase : cases) {
            long start = System.nanoTime();

            searchFunction.apply(evaluationCase.question());

            long duration = System.nanoTime() - start;
            durations.add(duration);
        }

        @SuppressWarnings("null")
        double average = durations.stream()
                .mapToLong(Long::longValue)
                .average()
                .orElse(0);
        @SuppressWarnings("null")
        long min = durations.stream()
                .mapToLong(Long::longValue)
                .min()
                .orElse(0);
        @SuppressWarnings("null")
        long max = durations.stream()
                .mapToLong(Long::longValue)
                .max()
                .orElse(0);

        return new RetrievalLatency(
                average / 1_000_000,
                min / 1_000_000.0,
                max / 1_000_000.0);
    }

    private double calculateEstimatedCost(long inputTokens, long outputTokens) {

        final double INPUT_PRICE_PER_MILLION = 0.30;
        final double OUTPUT_PRICE_PER_MILLION = 2.50;

        return (inputTokens * INPUT_PRICE_PER_MILLION
                + outputTokens * OUTPUT_PRICE_PER_MILLION) / 1_000_000;
    }
}
