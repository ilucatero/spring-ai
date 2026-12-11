package com.ilucatero.springai.chat_cs_adv_rag.ingestion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

@Service
public class KnowledgeIngestionService {

    private final VectorStore vectorStore;
    private final ResourcePatternResolver resourceResolver;
    private final TokenTextSplitter tokenTextSplitter;

    public KnowledgeIngestionService(VectorStore vectorStore,
            ResourcePatternResolver resourceResolver,
            TokenTextSplitter tokenTextSplitter) {
        this.vectorStore = vectorStore;
        this.resourceResolver = resourceResolver;
        this.tokenTextSplitter = tokenTextSplitter;
    }

    public void ingestDocuments() {
        try {
            var resources = resourceResolver.getResources("classpath*:knowledge/*.md");

            var documents = java.util.Arrays.stream(resources)
                    .map(this::toDocument)
                    .toList();

            if (!documents.isEmpty()) {
                var chunks = tokenTextSplitter.apply(documents);
                if (!chunks.isEmpty()) {
                    vectorStore.add(chunks);
                }

            }

        } catch (IOException e) {
            throw new IllegalStateException("Unable to load knowledge documents", e);
        }
    }

    private Document toDocument(Resource resource) {
        try {
            var content = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);

            return new Document(content, Map.of("source", resource.getFilename()));

        } catch (IOException e) {
            throw new IllegalStateException("Unable to read " + resource.getFilename(), e);
        }
    }
}
