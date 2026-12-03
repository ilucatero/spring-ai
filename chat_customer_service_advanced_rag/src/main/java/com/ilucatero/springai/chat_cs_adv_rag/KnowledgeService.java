package com.ilucatero.springai.chat_cs_adv_rag;

import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchService;

@Service
public class KnowledgeService {

    private final KnowledgeSearchService searchService;
    private final KnowledgeContextBuilder contextBuilder;
    private final KnowledgeRelevanceService relevanceService;

    public KnowledgeService(
            KnowledgeSearchService searchService,
            KnowledgeContextBuilder contextBuilder,
            KnowledgeRelevanceService relevanceService) {
        this.searchService = searchService;
        this.contextBuilder = contextBuilder;
        this.relevanceService = relevanceService;
    }

    public String retrieveContext(String question) {
        var results = searchService.search(question);

        System.out.println("Search results: " + results.size());

        var relevantResults = results.stream()
                .filter(result -> {
                    var relevant = relevanceService.isRelevant(
                            question,
                            result.document().getText());

                    System.out.println(
                            "Source: " + result.document().getMetadata().get("source")
                                    + " | Relevant: " + relevant);

                    return relevant;
                })
                .toList();

        System.out.println("Relevant results: " + relevantResults.size());

        return contextBuilder.buildContext(relevantResults);
    }
}
