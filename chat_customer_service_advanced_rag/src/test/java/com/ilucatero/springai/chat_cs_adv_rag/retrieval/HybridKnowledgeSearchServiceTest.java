package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class HybridKnowledgeSearchServiceTest {

    @Autowired
    private HybridKnowledgeSearchService hybridSearchService;

    @Test
    void shouldFindRelevantDocumentUsingHybridSearch() {

        var results = hybridSearchService.search("How many days do customers have to return a product?");

        assertThat(results).isNotEmpty();

        assertThat(results).anySatisfy(result ->
            assertThat(result.document().getMetadata().get("source"))
                .isEqualTo("return-policy.md"));
    }

    @Test
    void shouldReturnAtMostNCandidates() {

        var results = hybridSearchService.search("return refund delivery order");

        assertThat(results).hasSizeLessThanOrEqualTo(10);
    }
}
