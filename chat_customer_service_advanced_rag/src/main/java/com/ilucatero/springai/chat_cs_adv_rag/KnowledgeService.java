package com.ilucatero.springai.chat_cs_adv_rag;

import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv_rag.retrieval.HybridKnowledgeSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRerankingService;

@Service
public class KnowledgeService {

    private final HybridKnowledgeSearchService searchService;
    private final KnowledgeContextBuilder contextBuilder;
    private final KnowledgeRelevanceService relevanceService;
    private final KnowledgeRerankingService rerankingService;

    public KnowledgeService(
            HybridKnowledgeSearchService searchService,
            KnowledgeContextBuilder contextBuilder,
            KnowledgeRelevanceService relevanceService,
            KnowledgeRerankingService rerankingService) {
        this.searchService = searchService;
        this.contextBuilder = contextBuilder;
        this.relevanceService = relevanceService;
        this.rerankingService = rerankingService;
    }

    public String retrieveContext(String question) {
        var searchResults = searchService.search(question);

        var rerankedResults = rerankingService.rerank(
                question,
                searchResults);

        var relevantResults = rerankedResults.stream()
                .filter(result -> relevanceService.isRelevant(
                        question,
                        result.document().getText()))
                .toList();

        return contextBuilder.buildContext(relevantResults);
    }
}
