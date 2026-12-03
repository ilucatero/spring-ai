package com.ilucatero.springai.chat_cs_adv_rag.ingestion;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TokenTextSplitterTest {

    @Test
    void shouldSplitDocumentIntoChunks() {
        // Given
        var content = """
                # Return Policy

                Customers can return eligible products within 30 days after delivery.
                Products must be unused, undamaged, and returned in their original packaging.

                Customers must contact support to initiate a return.
                They must provide their order ID and the reason for the return.

                Return shipping is free when the product is defective.
                For other reasons, customers are responsible for shipping costs.
                """;

        var document = new Document(
                content,
                Map.of("source", "return-policy.md"));

        var splitter = TokenTextSplitter.builder()
                .withChunkSize(20)
                .withMinChunkSizeChars(10)
                .withKeepSeparator(true)
                .build();

        // When
        List<Document> chunks = splitter.apply(List.of(document));

        // Then
        assertTrue(chunks.size() > 1);

        chunks.forEach(chunk -> {
            assertNotNull(chunk.getText());
            assertFalse(chunk.getText().isBlank());
            assertEquals("return-policy.md", chunk.getMetadata().get("source"));
        });
    }
}
