package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ilucatero.springai.chat_cs_adv_rag.RagTestConfiguration;

@SpringBootTest(classes = RagTestConfiguration.class)
class KnowledgeRelevanceServiceTest {

    @Autowired
    private KnowledgeRelevanceService relevanceService;

    @Test
    void shouldIdentifyRelevantDocument() {
        var document = """
                Customers can return eligible products within
                30 calendar days after delivery.
                Products must be unused and in their original packaging.
                """;

        assertTrue(relevanceService.isRelevant(
                "How many days do customers have to return a product?",
                document));
    }

    @Test
    void shouldRejectIrrelevantDocument() {
        var document = """
                Customers can return eligible products within
                30 calendar days after delivery.
                Products must be unused and in their original packaging.
                """;

        assertFalse(relevanceService.isRelevant(
                "Do you offer product exchanges?",
                document));
    }
}
