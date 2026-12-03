package com.ilucatero.springai.chat_cs_adv_rag.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KnowledgeIngestionServiceTest {

    @Mock
    private VectorStore vectorStore;

    @Mock
    private ResourcePatternResolver resourceResolver;

    @Mock
    private TokenTextSplitter tokenTextSplitter;

    @Mock
    private Resource resource;

    @InjectMocks
    private KnowledgeIngestionService ingestionService;

    @Test
    void shouldLoadSplitAndStoreDocuments() throws Exception {
        // Given
        var content = """
                # Return Policy

                Customers can return eligible products within 30 days.
                Products must be unused and in their original packaging.
                """;

        when(resourceResolver.getResources("classpath*:knowledge/*.md"))
                .thenReturn(new Resource[]{resource});

        when(resource.getInputStream())
                .thenReturn(new ByteArrayInputStream(
                        content.getBytes(StandardCharsets.UTF_8)));

        when(resource.getFilename()).thenReturn("return-policy.md");

        var document = new Document(
                content,
                java.util.Map.of("source", "return-policy.md"));

        var chunks = java.util.List.of(document);

        when(tokenTextSplitter.apply(anyList())).thenReturn(chunks);

        // When
        ingestionService.ingestDocuments();

        // Then
        verify(resourceResolver).getResources("classpath*:knowledge/*.md");
        verify(tokenTextSplitter).apply(argThat(docs -> docs.size() == 1));
        verify(vectorStore).add(chunks);
    }
}
