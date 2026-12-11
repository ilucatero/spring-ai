
package com.ilucatero.springai.chat_cs_adv_rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;

import com.ilucatero.springai.chat_cs_adv_rag.retrieval.HybridKnowledgeSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextCompressionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeQueryExpansionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRerankingService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchResult;

@ExtendWith(MockitoExtension.class)
class KnowledgeServiceTest {

    @Mock
    private HybridKnowledgeSearchService searchService;

    @Mock
    private KnowledgeContextBuilder contextBuilder;

    @Mock
    private KnowledgeRelevanceService relevanceService;

    @Mock
    private KnowledgeRerankingService rerankingService;

    @Mock
    private KnowledgeQueryExpansionService queryExpansionService;

    @Mock
    private KnowledgeContextCompressionService compressionService;

    @InjectMocks
    private KnowledgeService knowledgeService;

    @Test
    void shouldNotRerankWhenTopResultScoreIsAboveThreshold() {

        String question = "What is the return period?";
        String query1 = "How long can customers return products?";

        when(queryExpansionService.expand(question))
                .thenReturn(List.of(query1));

        Document document = new Document(
                "Customers can return products within 30 days.");

        KnowledgeSearchResult searchResult = new KnowledgeSearchResult(document, 0.03);

        when(searchService.search(question))
                .thenReturn(List.of(searchResult));

        when(searchService.search(query1))
                .thenReturn(List.of(searchResult));

        List<KnowledgeSearchResult> mergedResults = List.of(
                new KnowledgeSearchResult(document, 2.0 / 61.0));

        when(relevanceService.filterRelevant(question, mergedResults))
                .thenReturn(mergedResults);

        when(compressionService.compress(question, mergedResults))
                .thenReturn(mergedResults);

        when(contextBuilder.build(mergedResults))
                .thenReturn("Return policy context");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEqualTo("Return policy context");

        verify(rerankingService, never())
                .rerank(anyString(), anyList());

        verify(relevanceService)
                .filterRelevant(question, mergedResults);

        verify(compressionService)
                .compress(question, mergedResults);

        verify(contextBuilder)
                .build(mergedResults);
    }

    @Test
    void shouldRerankWhenTopResultScoreIsBelowThreshold() {

        String question = "What is the return period?";

        Document document = new Document(
                "Customers can return products within 30 days.");

        KnowledgeSearchResult mergedResult = new KnowledgeSearchResult(document, 1.0 / 61.0);

        KnowledgeSearchResult rerankedResult = new KnowledgeSearchResult(document, 0.03);

        when(searchService.search(question))
                .thenReturn(List.of(
                        new KnowledgeSearchResult(document, 0.04)));

        when(rerankingService.rerank(question, List.of(mergedResult)))
                .thenReturn(List.of(rerankedResult));

        when(relevanceService.filterRelevant(question, List.of(rerankedResult)))
                .thenReturn(List.of(rerankedResult));

        when(compressionService.compress(question, List.of(rerankedResult)))
                .thenReturn(List.of(rerankedResult));

        when(contextBuilder.build(List.of(rerankedResult)))
                .thenReturn("Return policy context");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEqualTo("Return policy context");

        verify(rerankingService)
                .rerank(question, List.of(mergedResult));

        verify(relevanceService)
                .filterRelevant(question, List.of(rerankedResult));

        verify(compressionService)
                .compress(question, List.of(rerankedResult));

        verify(contextBuilder)
                .build(List.of(rerankedResult));
    }

    @Test
    void shouldNotRerankWhenSearchReturnsNoResults() {

        String question = "Unknown question";

        when(searchService.search(question))
                .thenReturn(List.of());

        when(relevanceService.filterRelevant(question, List.of()))
                .thenReturn(List.of());

        when(compressionService.compress(question, List.of()))
                .thenReturn(List.of());

        when(contextBuilder.build(List.of()))
                .thenReturn("");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEmpty();

        verify(rerankingService, never())
                .rerank(anyString(), anyList());

        verify(relevanceService)
                .filterRelevant(question, List.of());

        verify(compressionService)
                .compress(question, List.of());

        verify(contextBuilder)
                .build(List.of());
    }

    @Test
    void shouldMergeAndDeduplicateResultsFromExpandedQueries() {

        String question = "What is the return period?";
        String query1 = "How long can customers return products?";
        String query2 = "What is the product return deadline?";

        when(queryExpansionService.expand(question))
                .thenReturn(List.of(query1, query2));

        Document duplicateDocument = new Document(
                "Customers can return products within 30 days.",
                Map.of("source", "return-policy.md"));

        Document anotherDocument = new Document(
                "Products must be unused and in their original packaging.",
                Map.of("source", "return-policy.md"));

        KnowledgeSearchResult originalResult = new KnowledgeSearchResult(duplicateDocument, 0.02);

        KnowledgeSearchResult betterDuplicateResult = new KnowledgeSearchResult(duplicateDocument, 0.04);

        KnowledgeSearchResult anotherResult = new KnowledgeSearchResult(anotherDocument, 0.03);

        when(searchService.search(question))
                .thenReturn(List.of(originalResult));

        when(searchService.search(query1))
                .thenReturn(List.of(betterDuplicateResult, anotherResult));

        when(searchService.search(query2))
                .thenReturn(List.of(originalResult));

        // Expected RRF scores:
        // Duplicate document: 1/61 + 1/61 + 1/61 = 3/61
        // Another document: 1/62
        List<KnowledgeSearchResult> expectedResults = List.of(
                new KnowledgeSearchResult(duplicateDocument, 3.0 / 61.0),
                new KnowledgeSearchResult(anotherDocument, 1.0 / 62.0));

        when(relevanceService.filterRelevant(question, expectedResults))
                .thenReturn(expectedResults);

        when(compressionService.compress(question, expectedResults))
                .thenReturn(expectedResults);

        when(contextBuilder.build(expectedResults))
                .thenReturn("Merged context");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEqualTo("Merged context");

        verify(searchService).search(question);
        verify(searchService).search(query1);
        verify(searchService).search(query2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<KnowledgeSearchResult>> captor = ArgumentCaptor.forClass(List.class);

        verify(relevanceService).filterRelevant(eq(question), captor.capture());

        List<KnowledgeSearchResult> actualResults = captor.getValue();

        assertThat(actualResults).hasSize(2);

        assertThat(actualResults.get(0).document().getText())
                .isEqualTo(duplicateDocument.getText());

        assertThat(actualResults.get(0).score())
                .isCloseTo(3.0 / 61.0, within(0.00001));

        assertThat(actualResults.get(1).document().getText())
                .isEqualTo(anotherDocument.getText());

        assertThat(actualResults.get(1).score())
                .isCloseTo(1.0 / 62.0, within(0.00001));

        verify(compressionService)
                .compress(question, expectedResults);

        verify(contextBuilder)
                .build(expectedResults);

        verify(rerankingService, never())
                .rerank(anyString(), anyList());
    }

    @Test
    void shouldBuildContextUsingCompressedResults() {

        String question = "How many days do customers have to return a product?";

        KnowledgeSearchResult mergedResult = new KnowledgeSearchResult(
                new Document("Long document containing several unrelated details."),
                1.0 / 61.0);

        KnowledgeSearchResult rerankedResult = new KnowledgeSearchResult(
                new Document("Long document containing several unrelated details."),
                0.04);

        KnowledgeSearchResult relevantResult = new KnowledgeSearchResult(
                new Document("Customers can return products within 30 calendar days."),
                0.04);

        KnowledgeSearchResult compressedResult = new KnowledgeSearchResult(
                new Document("Return period: 30 calendar days."),
                0.04);

        when(searchService.search(question))
                .thenReturn(List.of(mergedResult));

        when(rerankingService.rerank(question, List.of(mergedResult)))
                .thenReturn(List.of(rerankedResult));

        when(relevanceService.filterRelevant(question, List.of(rerankedResult)))
                .thenReturn(List.of(relevantResult));

        when(compressionService.compress(question, List.of(relevantResult)))
                .thenReturn(List.of(compressedResult));

        when(contextBuilder.build(List.of(compressedResult)))
                .thenReturn("Return period: 30 calendar days.");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context)
                .isEqualTo("Return period: 30 calendar days.");

        verify(rerankingService)
                .rerank(question, List.of(mergedResult));

        verify(relevanceService)
                .filterRelevant(question, List.of(rerankedResult));

        verify(compressionService)
                .compress(question, List.of(relevantResult));

        verify(contextBuilder)
                .build(List.of(compressedResult));
    }

}
