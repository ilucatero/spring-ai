package com.ilucatero.springai.chat_cs_adv_rag;

import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchService;

/** Facade hiding the RAG implementation and exposing the main entry point. */
@Service
public class KnowledgeService {

    private final KnowledgeSearchService searchService;
    private final KnowledgeContextBuilder contextBuilder;

    public KnowledgeService(KnowledgeSearchService searchService, KnowledgeContextBuilder contextBuilder) {
        this.searchService = searchService;
        this.contextBuilder = contextBuilder;
    }

    public String retrieveContext(String question) {
        var results = searchService.search(question);
        return contextBuilder.buildContext(results);
    }
}
