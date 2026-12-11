
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KnowledgeSearchServiceTest {

    @Mock
    private VectorStore vectorStore;

    @InjectMocks
    private KnowledgeSearchService searchService;

    @Test
    void shouldReturnRelevantDocuments() {
        // Given
        var query = "How can I return a product?";

        var expectedDocuments = List.of(
                new Document("Products can be returned within 30 days."),
                new Document("Customers must contact support to initiate a return."),
                new Document("Returned products must be unused."));

        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(expectedDocuments);

        // When
        var results = searchService.search(query);

        // Then
        assertEquals(3, results.size());
        results.forEach(result -> expectedDocuments.contains(result.document()));

        verify(vectorStore).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void shouldApplySimilarityThreshold() {

        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of());

        searchService.search("return policy");

        var captor = ArgumentCaptor.forClass(SearchRequest.class);

        verify(vectorStore).similaritySearch(captor.capture());

        assertEquals(0.55, captor.getValue().getSimilarityThreshold());
        assertEquals(3, captor.getValue().getTopK());
    }

    @Test
    void shouldReturnDocumentsWithSimilarityScores() {

        var document = new Document("Return policy content");

        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(document));

        var results = searchService.search("return policy");

        assertEquals(1, results.size());
        assertSame(document, results.get(0).document());
        assertEquals(document.getScore(), results.get(0).score());

        verify(vectorStore).similaritySearch(any(SearchRequest.class));
    }
}
