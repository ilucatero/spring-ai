package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeFaithfulnessService {

    private final ChatClient chatClient;

    public KnowledgeFaithfulnessService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    public boolean isFaithful(String context, String answer) {

        var result = chatClient.prompt()
                .system("""
                        You are an evaluator assessing the faithfulness of an answer.

                        Determine whether every factual claim in the answer
                        is supported by the provided context.

                        Rules:
                        - Do not use external knowledge.
                        - A claim must be directly supported by the context.
                        - If even one factual claim is unsupported, answer NO.
                        - Ignore stylistic differences and harmless reformulations.
                        - Answer with exactly YES or NO.
                        """)
                .user("""
                        Context:
                        %s

                        Answer:
                        %s
                        """.formatted(context, answer))
                .call()
                .content();

        return result != null && result.trim().equalsIgnoreCase("YES");
    }
}
