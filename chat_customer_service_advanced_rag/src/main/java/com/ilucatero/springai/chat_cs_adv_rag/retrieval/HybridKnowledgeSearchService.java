package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

@Service
public class HybridKnowledgeSearchService {

    private static final int RRF_K = 60;
    private static final int TOP_K = 3;

    private final KnowledgeSearchService vectorSearchService;
    private final KnowledgeKeywordSearchService keywordSearchService;

    public HybridKnowledgeSearchService(
            KnowledgeSearchService vectorSearchService,
            KnowledgeKeywordSearchService keywordSearchService) {
        this.vectorSearchService = vectorSearchService;
        this.keywordSearchService = keywordSearchService;
    }

    @SuppressWarnings("null")
    public List<KnowledgeSearchResult> search(String query) {

        var vectorResults = vectorSearchService.search(query);
        var keywordResults = keywordSearchService.search(query);

        Map<String, FusionResult> fusedResults = new LinkedHashMap<>();

        addResults(fusedResults, vectorResults);
        addResults(fusedResults, keywordResults);

        return fusedResults.values().stream()
                .sorted(Comparator.comparingDouble(
                        FusionResult::score).reversed())
                .limit(TOP_K)
                .map(result -> new KnowledgeSearchResult(
                        result.document(), result.score()))
                .toList();
    }

    private void addResults(
            Map<String, FusionResult> fusedResults,
            List<KnowledgeSearchResult> results) {

        for (int i = 0; i < results.size(); i++) {

            Document document = results.get(i).document();
            String key = document.getId();

            double rrfScore = 1.0 / (RRF_K + i + 1);

            fusedResults.compute(key, (id, existing) -> {
                if (existing == null) {
                    return new FusionResult(document, rrfScore);
                }

                return new FusionResult(
                        document,
                        existing.score() + rrfScore);
            });
        }
    }

    private record FusionResult(Document document, double score) {
    }
}
