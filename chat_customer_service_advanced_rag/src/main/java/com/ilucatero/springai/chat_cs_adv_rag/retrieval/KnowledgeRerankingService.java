package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeRerankingService {

    private static final int TOP_K = 3;

    private static final Pattern SCORE_PATTERN = Pattern.compile("\\b(10|[0-9])\\b");

    private final ChatClient chatClient;
    private final Map<String, Double> scoreCache = new ConcurrentHashMap<>();
    private final AtomicLong llmCallCount = new AtomicLong();
    private final AtomicLong cacheHitCount = new AtomicLong();
    private final AtomicLong inputTokenCount = new AtomicLong();
    private final AtomicLong outputTokenCount = new AtomicLong();

    public KnowledgeRerankingService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @SuppressWarnings("null")
    public List<KnowledgeSearchResult> rerank(String question, List<KnowledgeSearchResult> candidates) {

        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }

        return candidates.stream()
                .map(candidate -> new KnowledgeSearchResult(
                        candidate.document(),
                        calculateRelevanceScore(question, candidate.document().getText())))
                .sorted(Comparator.comparingDouble(KnowledgeSearchResult::score).reversed())
                .limit(TOP_K)
                .toList();
    }

    private double calculateRelevanceScore(String question, String documentContent) {

        var cacheKey = question + "::" + documentContent;

        var cachedScore = scoreCache.get(cacheKey);
        if (cachedScore != null) {
            cacheHitCount.incrementAndGet();
            return cachedScore;
        }

        return scoreCache.computeIfAbsent(cacheKey, key -> {
            llmCallCount.incrementAndGet();
            return calculateScoreWithLlm(question, documentContent);
        });
    }

    private double calculateScoreWithLlm(String question, String documentContent) {
        var prompt = """
                You are an expert document relevance evaluator.

                Your task is to evaluate how directly a document answers
                the user's question.

                IMPORTANT BUSINESS DISTINCTIONS:

                - Product returns concern returning a product,
                  return eligibility, return conditions and damaged products.
                - Refunds concern reimbursement, refund processing,
                  refund delays and payment methods.
                - Delivery concerns shipping, tracking and delivery delays.

                Do not confuse these topics just because they are related.

                For example:
                - A question about returning a damaged product
                  must prioritize the return policy.
                - A question about when money will be refunded
                  must prioritize the refund policy.
                - A question about tracking a package
                  must prioritize the delivery policy.

                SCORING:
                - 0: Completely irrelevant.
                - 3: Mentions a related business topic but does not answer.
                - 5: Partially relevant.
                - 8: Directly answers most of the question.
                - 10: Directly and completely answers the question.

                Prioritize the document that answers the actual intent
                of the question, not merely one containing related concepts.

                Question:
                %s

                Document:
                %s

                Return ONLY one integer between 0 and 10.
                """.formatted(question, documentContent);

        var chatResponse = chatClient.prompt()
                .user(prompt)
                .call()
                .chatResponse();

        System.out.println("===== CHAT RESPONSE METADATA =====");
        System.out.println(chatResponse.getMetadata());

        var usage = chatResponse.getMetadata().getUsage();

        System.out.println("===== TOKEN USAGE =====");
        System.out.println("Usage: " + usage);

        if (usage != null) {
            System.out.println("Prompt tokens: " + usage.getPromptTokens());
            System.out.println("Completion tokens: " + usage.getCompletionTokens());
            System.out.println("Native usage: " + usage.getNativeUsage());
        }

        if (usage != null) {
            inputTokenCount.addAndGet(usage.getPromptTokens());
            outputTokenCount.addAndGet(usage.getCompletionTokens());
        }

        String response = chatResponse.getResult()
                .getOutput()
                .getText();

        if (response == null) {
            return 0;
        }

        var matcher = SCORE_PATTERN.matcher(response.trim());

        if (!matcher.find()) {
            return 0;
        }

        return Integer.parseInt(matcher.group());
    }

    public void clearCache() {
        scoreCache.clear();
    }

    public long getLlmCallCount() {
        return llmCallCount.get();
    }

    public long getCacheHitCount() {
        return cacheHitCount.get();
    }

    public long getInputTokenCount() {
        return inputTokenCount.get();
    }

    public long getOutputTokenCount() {
        return outputTokenCount.get();
    }

    public void resetMetrics() {
        llmCallCount.set(0);
        cacheHitCount.set(0);
        inputTokenCount.set(0);
        outputTokenCount.set(0);
    }
}
