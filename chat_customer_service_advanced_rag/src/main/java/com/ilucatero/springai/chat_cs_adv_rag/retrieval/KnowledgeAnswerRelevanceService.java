package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeAnswerRelevanceService {

    private final ChatClient chatClient;

    public KnowledgeAnswerRelevanceService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    public boolean isRelevant(String question, String answer) {

        var result = chatClient.prompt()
                .system("""
                        You are an evaluator assessing answer relevance.

                        Determine whether the answer directly addresses
                        the user's question.

                        Rules:
                        - Evaluate relevance, not factual correctness.
                        - The answer must address the main intent of the question.
                        - Related information that does not answer the question
                          is not relevant.
                        - Do not require exact wording.
                        - Answer with exactly YES or NO.
                        """)
                .user("""
                        Question:
                        %s

                        Answer:
                        %s
                        """.formatted(question, answer))
                .call()
                .content();

        return result != null && result.trim().equalsIgnoreCase("YES");
    }
}
