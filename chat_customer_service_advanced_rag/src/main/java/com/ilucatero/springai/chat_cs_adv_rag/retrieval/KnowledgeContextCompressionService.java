
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeContextCompressionService {

    private final ChatClient chatClient;

    public KnowledgeContextCompressionService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * Compresses the content of each retrieved document
     * while preserving its metadata and relevance score.
     */
    public List<KnowledgeSearchResult> compress(String question, List<KnowledgeSearchResult> results) {

        if (results == null || results.isEmpty()) {
            return List.of();
        }

        return results.stream()
                .map(result -> compressDocument(question, result))
                .toList();
    }

    private KnowledgeSearchResult compressDocument(String question, KnowledgeSearchResult result) {

        Document original = result.document();

        try {
            String compressedContent = chatClient.prompt()
                    .system("""
                            You are a context compression component for a RAG system.

                            Your task is to extract only the information from the
                            provided document that is useful to answer the question.

                            Rules:
                            - Use exclusively information from the document.
                            - Never add assumptions or external knowledge.
                            - Preserve important facts, dates, numbers and conditions.
                            - Do not answer the question directly.
                            - Return only the extracted information.
                            - If no information is relevant, return the original content.
                            """)
                    .user("""
                            Question:
                            %s

                            Document:
                            %s
                            """.formatted(question, original.getText()))
                    .call()
                    .content();

            if (compressedContent == null || compressedContent.isBlank()) {
                return result;
            }

            Document compressedDocument = Document.builder()
                    .id(original.getId())
                    .text(compressedContent.trim())
                    .metadata(original.getMetadata())
                    .score(original.getScore())
                    .build();

            return new KnowledgeSearchResult(compressedDocument, result.score());

        } catch (Exception exception) {
            // Compression must not break the RAG retrieval pipeline.
            return result;
        }
    }
}
