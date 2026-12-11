package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import org.springframework.ai.document.Document;

public record KnowledgeSearchResult(
        Document document,
        Double score) {
}
