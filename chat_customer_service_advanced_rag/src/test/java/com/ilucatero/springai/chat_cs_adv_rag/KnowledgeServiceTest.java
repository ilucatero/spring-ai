
package com.ilucatero.springai.chat_cs_adv_rag;

import static org.assertj.core.api.Assertions.assertThat;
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

    @InjectMocks
    private KnowledgeService knowledgeService;

    @Test
    void shouldNotRerankWhenTopResultScoreIsAboveThreshold() {

        String question = "What is the return period?";

        Document document = new Document(
                "Customers can return products within 30 days.");

        KnowledgeSearchResult searchResult = new KnowledgeSearchResult(document, 0.03);

        when(searchService.search(question))
                .thenReturn(List.of(searchResult));

        when(relevanceService.filterRelevant(
                question, List.of(searchResult)))
                .thenReturn(List.of(searchResult));

        when(contextBuilder.build(List.of(searchResult)))
                .thenReturn("Return policy context");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEqualTo("Return policy context");

        verify(rerankingService, never())
                .rerank(anyString(), anyList());

        verify(relevanceService)
                .filterRelevant(question, List.of(searchResult));

        verify(contextBuilder)
                .build(List.of(searchResult));
    }

    @Test
    void shouldRerankWhenTopResultScoreIsBelowThreshold() {

        String question = "What is the return period?";

        Document document = new Document(
                "Customers can return products within 30 days.");

        KnowledgeSearchResult lowScoreResult = new KnowledgeSearchResult(document, 0.01);

        KnowledgeSearchResult rerankedResult = new KnowledgeSearchResult(document, 0.03);

        when(searchService.search(question))
                .thenReturn(List.of(lowScoreResult));

        when(rerankingService.rerank(
                question, List.of(lowScoreResult)))
                .thenReturn(List.of(rerankedResult));

        when(relevanceService.filterRelevant(
                question, List.of(rerankedResult)))
                .thenReturn(List.of(rerankedResult));

        when(contextBuilder.build(List.of(rerankedResult)))
                .thenReturn("Return policy context");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEqualTo("Return policy context");

        verify(rerankingService)
                .rerank(question, List.of(lowScoreResult));

        verify(relevanceService)
                .filterRelevant(question, List.of(rerankedResult));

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

        when(contextBuilder.build(List.of()))
                .thenReturn("");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEmpty();

        verify(rerankingService, never())
                .rerank(anyString(), anyList());

        verify(relevanceService)
                .filterRelevant(question, List.of());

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

        List<KnowledgeSearchResult> expectedResults = List.of(betterDuplicateResult, anotherResult);

        when(relevanceService.filterRelevant(question, expectedResults))
                .thenReturn(expectedResults);

        when(contextBuilder.build(expectedResults))
                .thenReturn("Merged context");

        String context = knowledgeService.retrieveContext(question);

        assertThat(context).isEqualTo("Merged context");

        // Every query must trigger a search
        verify(searchService).search(question);
        verify(searchService).search(query1);
        verify(searchService).search(query2);

        // All results must be merged, deduplicated and sorted
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<KnowledgeSearchResult>> captor = ArgumentCaptor.forClass(List.class);

        verify(relevanceService).filterRelevant(
                eq(question), captor.capture());

        List<KnowledgeSearchResult> actualResults = captor.getValue();

        assertThat(actualResults).hasSize(2);

        // The duplicate must keep its best score
        assertThat(actualResults.get(0).score()).isEqualTo(0.04);
        assertThat(actualResults.get(0).document().getText())
                .isEqualTo(duplicateDocument.getText());

        assertThat(actualResults.get(1).score()).isEqualTo(0.03);

        // No reranking because the best score is above the threshold
        verify(rerankingService, never()).rerank(anyString(), anyList());
    }

}
