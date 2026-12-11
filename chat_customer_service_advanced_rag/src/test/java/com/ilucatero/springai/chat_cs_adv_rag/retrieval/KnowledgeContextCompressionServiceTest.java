
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;

@ExtendWith(MockitoExtension.class)
class KnowledgeContextCompressionServiceTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient chatClient;

    private KnowledgeContextCompressionService compressionService;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);

        compressionService = new KnowledgeContextCompressionService(
                chatClientBuilder);
    }

    @Test
    void shouldReturnEmptyListWhenResultsAreNull() {

        List<KnowledgeSearchResult> compressed = compressionService.compress("return period", null);

        assertThat(compressed).isEmpty();
    }

    @Test
    void shouldReturnEmptyListWhenResultsAreEmpty() {

        List<KnowledgeSearchResult> compressed = compressionService.compress("return period", List.of());

        assertThat(compressed).isEmpty();
    }

    @Test
    void shouldCompressDocumentAndPreserveMetadataAndScores() {

        KnowledgeSearchResult original = createResult(
                "Customers can return products within 30 calendar days. "
                        + "Our company was founded in 2010 and operates in Europe.");

        when(chatClient.prompt()
                .system(anyString())
                .user(anyString())
                .call()
                .content())
                .thenReturn("Customers can return products within 30 calendar days.");

        List<KnowledgeSearchResult> compressed = compressionService.compress(
                "How many days do customers have to return a product?",
                List.of(original));

        assertThat(compressed).hasSize(1);

        KnowledgeSearchResult compressedResult = compressed.get(0);

        assertThat(compressedResult.document().getText())
                .isEqualTo("Customers can return products within 30 calendar days.");

        assertThat(compressedResult.document().getId())
                .isEqualTo(original.document().getId());

        assertThat(compressedResult.document().getMetadata())
                .isEqualTo(original.document().getMetadata());

        assertThat(compressedResult.document().getScore())
                .isEqualTo(original.document().getScore());

        assertThat(compressedResult.score())
                .isEqualTo(original.score());
    }

    @Test
    void shouldKeepOriginalResultWhenLlmReturnsBlankContent() {

        KnowledgeSearchResult original = createResult(
                "Customers can return products within 30 calendar days.");

        when(chatClient.prompt()
                .system(anyString())
                .user(anyString())
                .call()
                .content())
                .thenReturn(" ");

        List<KnowledgeSearchResult> compressed = compressionService.compress("return period", List.of(original));

        assertThat(compressed).hasSize(1);
        assertThat(compressed.get(0)).isSameAs(original);
    }

    @Test
    void shouldKeepOriginalResultWhenLlmThrowsException() {

        KnowledgeSearchResult original = createResult(
                "Customers can return products within 30 calendar days.");

        when(chatClient.prompt()
                .system(anyString())
                .user(anyString())
                .call()
                .content())
                .thenThrow(new RuntimeException("LLM unavailable"));

        List<KnowledgeSearchResult> compressed = compressionService.compress("return period", List.of(original));

        assertThat(compressed).hasSize(1);
        assertThat(compressed.get(0)).isSameAs(original);
    }

    private KnowledgeSearchResult createResult(String content) {

        Document document = Document.builder()
                .id("document-1")
                .text(content)
                .metadata(Map.of(
                        "source", "return-policy.md",
                        "category", "returns"))
                .score(0.85)
                .build();

        return new KnowledgeSearchResult(document, 0.75);
    }
}
