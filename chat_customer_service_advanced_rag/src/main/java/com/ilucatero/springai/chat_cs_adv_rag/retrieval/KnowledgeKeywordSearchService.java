package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

@Service
public class KnowledgeKeywordSearchService {

    private static final double K1 = 1.5;
    private static final double B = 0.75;

    private static final Pattern TOKEN_PATTERN = Pattern.compile("[\\p{L}\\p{N}]+");

    private final ResourcePatternResolver resourceResolver;
    private final TokenTextSplitter textSplitter;

    private final List<IndexedDocument> index = new ArrayList<>();

    public KnowledgeKeywordSearchService(
            ResourcePatternResolver resourceResolver,
            TokenTextSplitter textSplitter) {
        this.resourceResolver = resourceResolver;
        this.textSplitter = textSplitter;
    }

    public synchronized void rebuildIndex() {
        index.clear();

        try {
            var resources = resourceResolver.getResources(
                    "classpath*:knowledge/*.md");

            var documents = java.util.Arrays.stream(resources)
                    .map(this::toDocument)
                    .toList();

            var chunks = textSplitter.apply(documents);

            for (var chunk : chunks) {
                var terms = tokenize(chunk.getText());

                index.add(new IndexedDocument(
                        chunk,
                        terms,
                        terms.size()));
            }

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to build keyword index", e);
        }
    }

    public synchronized List<KnowledgeSearchResult> search(String query) {

        if (index.isEmpty()) {
            return List.of();
        }

        var queryTerms = tokenize(query);

        if (queryTerms.isEmpty()) {
            return List.of();
        }

        @SuppressWarnings("null")
        double averageLength = index.stream()
                .mapToInt(IndexedDocument::length)
                .average()
                .orElse(0);

        int documentCount = index.size();

        var results = index.stream()
                .map(document -> {
                    double score = calculateBm25(
                            queryTerms,
                            document,
                            documentCount,
                            averageLength);

                    return new KnowledgeSearchResult(
                            document.document(),
                            score);
                })
                .filter(result -> result.score() > 0)
                .sorted((a, b) -> Double.compare(b.score(), a.score()))
                .limit(3)
                .toList();

        return results;
    }

    private double calculateBm25(
            Map<String, Integer> queryTerms,
            IndexedDocument document,
            int documentCount,
            double averageLength) {

        double score = 0;

        for (var term : queryTerms.keySet()) {

            int termFrequency = document.terms().getOrDefault(term, 0);

            if (termFrequency == 0) {
                continue;
            }

            long documentFrequency = index.stream()
                    .filter(doc -> doc.terms().containsKey(term))
                    .count();

            double idf = Math.log(1 + (documentCount - documentFrequency + 0.5) / (documentFrequency + 0.5));

            double lengthNormalization = 1 - B + B * document.length() / averageLength;

            double termScore = idf
                    * (termFrequency * (K1 + 1))
                    / (termFrequency + K1 * lengthNormalization);

            score += termScore;
        }

        return score;
    }

    @SuppressWarnings("null")
    private Map<String, Integer> tokenize(String text) {
        var frequencies = new HashMap<String, Integer>();

        var matcher = TOKEN_PATTERN.matcher(
                text.toLowerCase(Locale.ROOT));

        while (matcher.find()) {
            frequencies.merge(matcher.group(), 1, Integer::sum);
        }

        return frequencies;
    }

    private Document toDocument(Resource resource) {
        try {
            var content = StreamUtils.copyToString(
                    resource.getInputStream(),
                    StandardCharsets.UTF_8);

            return new Document(
                    content,
                    Map.of("source", resource.getFilename()));

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to read " + resource.getFilename(), e);
        }
    }

    private record IndexedDocument(
            Document document,
            Map<String, Integer> terms,
            int length) {
    }
}
