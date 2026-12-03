package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

class KnowledgeContextBuilderTest {

    private final KnowledgeContextBuilder builder = new KnowledgeContextBuilder();

    @Test
    void shouldBuildContextFromSearchResults() {
        // given
        var document1 = new Document(
                "Returns are accepted within 30 days.",
                Map.of("source", "return-policy.md"));

        var document2 = new Document(
                "Refunds take 5 to 10 business days.",
                Map.of("source", "refund-policy.md"));

        var results = List.of(
                new KnowledgeSearchResult(document1, 0.67),
                new KnowledgeSearchResult(document2, 0.60));

        // when
        var context = builder.buildContext(results);

        // then
        assertTrue(context.contains("return-policy.md"));
        assertTrue(context.contains("refund-policy.md"));
        assertTrue(context.contains("Returns are accepted within 30 days."));
        assertTrue(context.contains("Refunds take 5 to 10 business days."));
    }

    @Test
    void shouldReturnEmptyContextWhenNoResults() {

        var context = builder.buildContext(List.of());

        assertTrue(context.isEmpty());
    }
}
