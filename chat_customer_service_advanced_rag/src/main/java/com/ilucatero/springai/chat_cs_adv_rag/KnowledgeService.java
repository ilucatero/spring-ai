package com.ilucatero.springai.chat_cs_adv_rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv_rag.retrieval.HybridKnowledgeSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeQueryExpansionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRerankingService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchResult;

@Service
public class KnowledgeService {

    private static final double RERANKING_THRESHOLD = 0.025;

    private final HybridKnowledgeSearchService searchService;
    private final KnowledgeContextBuilder contextBuilder;
    private final KnowledgeRelevanceService relevanceService;
    private final KnowledgeRerankingService rerankingService;
    private final KnowledgeQueryExpansionService queryExpansionService;

    public KnowledgeService(
            HybridKnowledgeSearchService searchService,
            KnowledgeContextBuilder contextBuilder,
            KnowledgeRelevanceService relevanceService,
            KnowledgeRerankingService rerankingService,
            KnowledgeQueryExpansionService queryExpansionService) {
        this.searchService = searchService;
        this.contextBuilder = contextBuilder;
        this.relevanceService = relevanceService;
        this.rerankingService = rerankingService;
        this.queryExpansionService = queryExpansionService;
    }

    public String retrieveContext(String question) {

        // 1. Generate alternative queries
        List<String> queries = new ArrayList<>();
        queries.add(question);
        queries.addAll(queryExpansionService.expand(question));

        queries = queries.stream()
                .filter(query -> query != null && !query.isBlank())
                .distinct()
                .toList();

        // 2. Search with every query
        List<List<KnowledgeSearchResult>> allResults = queries.stream()
                .map(searchService::search)
                .toList();

        // 3. Merge and deduplicate results
        var searchResults = mergeResults(allResults);

        // 4. Conditional reranking
        var resultsToEvaluate = searchResults;

        if (!searchResults.isEmpty()
                && searchResults.get(0).score() < RERANKING_THRESHOLD) {
            resultsToEvaluate = rerankingService.rerank(question, searchResults);
        }

        // 5. Filter relevant documents
        var relevantResults = relevanceService.filterRelevant(question, resultsToEvaluate);

        // 6. Build final context
        return contextBuilder.build(relevantResults);
    }

    @SuppressWarnings("null")
    private List<KnowledgeSearchResult> mergeResults(List<List<KnowledgeSearchResult>> searchResults) {

        Map<String, KnowledgeSearchResult> merged = new LinkedHashMap<>();

        for (var results : searchResults) {
            for (var result : results) {

                String source = String.valueOf(result.document().getMetadata().getOrDefault("source", "unknown"));

                String key = source + "|" + result.document().getText();

                merged.merge(key, result, (existing, candidate) -> candidate.score() > existing.score()
                        ? candidate
                        : existing);
            }
        }

        return merged.values().stream()
                .sorted(Comparator.comparing(KnowledgeSearchResult::score, Comparator.reverseOrder()))
                .toList();
    }

}
