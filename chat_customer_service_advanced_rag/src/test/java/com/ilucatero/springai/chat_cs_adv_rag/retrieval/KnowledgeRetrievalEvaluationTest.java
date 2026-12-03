package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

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

import com.ilucatero.springai.chat_cs_adv_rag.RagTestConfiguration;

import com.ilucatero.springai.chat_cs_adv_rag.config.RagChunkingConfiguration;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

@SpringBootTest(classes = RagTestConfiguration.class)
class KnowledgeRetrievalEvaluationTest {

    @Autowired
    @Qualifier("googleGenAiTextEmbedding")
    private EmbeddingModel embeddingModel;

    @Autowired
    private KnowledgeRelevanceService relevanceService;

    private KnowledgeSearchService searchService;

    @BeforeEach
    void setUp() {
        var vectorStore = SimpleVectorStore.builder(embeddingModel).build();

        var ingestionService = new KnowledgeIngestionService(
                vectorStore,
                new PathMatchingResourcePatternResolver(),
                new RagChunkingConfiguration().tokenTextSplitter());

        ingestionService.ingestDocuments();

        searchService = new KnowledgeSearchService(vectorStore);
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
}
