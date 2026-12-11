package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

public record KnowledgeEvaluationResult(
        String question,
        String context,
        String answer,
        boolean retrievalSuccessful,
        boolean faithful,
        boolean answerRelevant,
        boolean overall
) {}
