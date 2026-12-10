package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;

@Service
public class KnowledgeEvaluationService {

    private final KnowledgeService knowledgeService;
    private final KnowledgeFaithfulnessService faithfulnessService;
    private final KnowledgeAnswerRelevanceService answerRelevanceService;
    private final ChatClient chatClient;

    public KnowledgeEvaluationService(
            KnowledgeService knowledgeService,
            KnowledgeFaithfulnessService faithfulnessService,
            KnowledgeAnswerRelevanceService answerRelevanceService,
            ChatClient.Builder chatClientBuilder) {

        this.knowledgeService = knowledgeService;
        this.faithfulnessService = faithfulnessService;
        this.answerRelevanceService = answerRelevanceService;
        this.chatClient = chatClientBuilder.build();
    }

    public KnowledgeEvaluationResult evaluate(String question) {

        // 1. Retrieve context
        var context = knowledgeService.retrieveContext(question);
        boolean retrievalSuccessful = !context.isBlank();

        // 2. Generate answer
        var answer = chatClient.prompt()
                .system("""
                        Answer the question using only the provided context.

                        Rules:
                        - Do not use external knowledge.
                        - Do not invent information.
                        - If the context does not contain the answer,
                          explicitly say that you cannot find the information.
                        """)
                .user("""
                        Context:
                        %s

                        Question:
                        %s
                        """.formatted(context, question))
                .call()
                .content();

        // 3. Evaluate faithfulness
        boolean faithful = retrievalSuccessful
                && faithfulnessService.isFaithful(context, answer);

        // 4. Evaluate answer relevance
        boolean answerRelevant = answer != null
                && answerRelevanceService.isRelevant(question, answer);

        // 5. Calculate overall result
        boolean overall = retrievalSuccessful
                && faithful
                && answerRelevant;

        return new KnowledgeEvaluationResult(
                question,
                context,
                answer,
                retrievalSuccessful,
                faithful,
                answerRelevant,
                overall);
    }
}
