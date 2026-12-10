package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.ai.document.Document;

@SpringBootTest
class KnowledgeRerankingServiceTest {

    @Autowired
    private KnowledgeRerankingService rerankingService;

    @Test
    void shouldRankRelevantDocumentFirst() {

        var candidates = List.of(
                new KnowledgeSearchResult(
                        new Document(
                                "Our delivery policy explains that standard delivery takes 3 to 5 business days.",
                                Map.of("source", "delivery-policy.md")),
                        0.9),
                new KnowledgeSearchResult(
                        new Document(
                                "Customers can return eligible products within 30 calendar days after delivery.",
                                Map.of("source", "return-policy.md")),
                        0.5),
                new KnowledgeSearchResult(
                        new Document(
                                "Customers can request a refund for eligible returned products.",
                                Map.of("source", "refund-policy.md")),
                        0.7));

        var results = rerankingService.rerank(
                "How many days do customers have to return a product?",
                candidates);

        assertThat(results).hasSize(3);

        assertThat(results.get(0).document().getMetadata().get("source"))
                .isEqualTo("return-policy.md");
    }

    @Test
    void shouldReturnEmptyListWhenNoCandidates() {

        var results = rerankingService.rerank(
                "What is the return policy?",
                List.of());

        assertThat(results).isEmpty();
    }
}
