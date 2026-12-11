
package com.ilucatero.springai.chat_cs_adv.app.rag;

import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class KnowledgeRagIT {

    @Autowired
    private KnowledgeIngestionService ingestionService;

    @Autowired
    private KnowledgeSearchService searchService;

    @Test
    void shouldRetrieveRelevantKnowledge() {
        // Given
        ingestionService.ingestDocuments();

        // When
        var results = searchService.search("How can I return a product?");

        // Then
        assertFalse(results.isEmpty());

        results.forEach(result -> {
            System.out.println("Source: " + result.document().getMetadata().get("source"));
            System.out.println("Content: " + result.document().getText());
        });
    }

    @Test
    void shouldFilterIrrelevantDocuments() {
        // given
        ingestionService.ingestDocuments();

        // when
        var relevantResults = searchService.search("What is the return policy?");
        relevantResults.forEach(result -> {
            System.out.println("Source: " + result.document().getMetadata().get("source"));
            System.out.println("Score: " + result.score());
        });

        var irrelevantResults = searchService.search("How do I configure a Kubernetes cluster?");

        // then
        assertFalse(relevantResults.isEmpty());
        assertTrue(irrelevantResults.isEmpty());
    }

}
