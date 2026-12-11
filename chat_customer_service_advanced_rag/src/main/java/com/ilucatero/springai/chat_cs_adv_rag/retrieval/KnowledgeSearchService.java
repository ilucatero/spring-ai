
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.util.List;

import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeSearchService {

    private final VectorStore vectorStore;

    public KnowledgeSearchService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    public List<KnowledgeSearchResult> search(String query) {
        var searchRequest = SearchRequest.builder()
                .query(query)
                .topK(3) // take the most pertinent results
                .similarityThreshold(0.55) // remove results found under the threshold
                .build();

        var documents = vectorStore.similaritySearch(searchRequest);
        return documents.stream()
                .map(document -> new KnowledgeSearchResult(document, document.getScore()))
                .toList();
    }
}
