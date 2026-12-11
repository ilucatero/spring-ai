
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeQueryExpansionService {

    private final ChatClient chatClient;

    public KnowledgeQueryExpansionService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @SuppressWarnings("null")
    public List<String> expand(String question) {

        if (question == null || question.isBlank()) {
            return List.of();
        }

        String response = chatClient.prompt()
                .system("""
                        You are a search query expansion assistant.

                        Generate exactly 3 alternative search queries
                        that preserve the original question's intent.

                        Rules:
                        - Use different wording and relevant synonyms.
                        - Do not introduce new information.
                        - Do not answer the question.
                        - Keep each query concise.
                        - Return exactly 3 queries.
                        - Put each query on a separate line.
                        - Do not use numbering, bullets or explanations.
                        """)
                .user(question)
                .call()
                .content();

        if (response == null || response.isBlank()) {
            return List.of(question);
        }

        List<String> queries = response.lines()
                .map(String::trim)
                .filter(line -> !line.isBlank())
                .map(line -> line.replaceFirst("^[-*•\\d.)]+\\s*", ""))
                .filter(line -> !line.isBlank())
                .distinct()
                .limit(3)
                .toList();

        return queries.isEmpty()
                ? List.of(question)
                : queries;
    }
}
