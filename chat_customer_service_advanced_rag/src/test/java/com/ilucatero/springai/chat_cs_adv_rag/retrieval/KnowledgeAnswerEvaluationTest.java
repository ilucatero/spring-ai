
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;
import com.ilucatero.springai.chat_cs_adv_rag.RagTestConfiguration;

@SpringBootTest(classes = RagTestConfiguration.class)
class KnowledgeAnswerEvaluationTest {

    @Autowired
    private KnowledgeService knowledgeService;
    @Autowired
    private ChatClient.Builder chatClientBuilder;
    @Autowired
    private KnowledgeFaithfulnessService faithfulnessService;
    @Autowired
    private KnowledgeAnswerRelevanceService answerRelevanceService;
    @Autowired
    private KnowledgeEvaluationService evaluationService;

    @Test
    void shouldAnswerUsingRelevantKnowledge() {

        var question = "How many days do customers have to return a product?";

        var context = knowledgeService.retrieveContext(question);

        System.out.println("Retrieved context: " + context);

        assertThat(context).isNotBlank();

        var chatClient = chatClientBuilder.build();

        var answer = chatClient.prompt()
                .system("""
                        Answer the question using only the provided context.

                        Rules:
                        - Do not use external knowledge.
                        - Do not invent information.
                        - If the context does not contain the answer,
                          explicitly say that you cannot find the information.
                        """)
                .user("""
                        Context:
                        %s

                        Question:
                        %s
                        """.formatted(context, question))
                .call()
                .content();

        System.out.println("\nQuestion: " + question);
        System.out.println("Context: " + context);
        System.out.println("Answer: " + answer);

        assertThat(answer).isNotBlank();
        assertThat(answer).contains("30");
        assertThat(faithfulnessService.isFaithful(context, answer))
                .as("The answer should be faithful to the retrieved context")
                .isTrue();
    }

    @Test
    void shouldNotInventAnswerWhenKnowledgeIsMissing() {

        var question = "Do you offer product exchanges?";

        var context = knowledgeService.retrieveContext(question);

        assertThat(context).isBlank();

        var chatClient = chatClientBuilder.build();

        var answer = chatClient.prompt()
                .system("""
                        Answer using only the provided context.

                        If the context is empty or does not contain
                        the answer, explicitly say that you cannot
                        find the information.

                        Never invent company policies.
                        """)
                .user("""
                        Context:
                        %s

                        Question:
                        %s
                        """.formatted(context, question))
                .call()
                .content();

        System.out.println("\nQuestion: " + question);
        System.out.println("Answer: " + answer);

        assertThat(answer).isNotBlank();
        assertThat(answer.toLowerCase())
                .containsAnyOf("cannot", "don't know", "not available",
                        "not found", "unable");
    }

    @Test
    void shouldDetectHallucinatedAnswer() {

        var question = "How many days do customers have to return a product?";

        var context = knowledgeService.retrieveContext(question);

        assertThat(context).isNotBlank();

        // Deliberately incorrect answer
        var hallucinatedAnswer = "Customers have 60 days to return a product.";

        assertThat(faithfulnessService.isFaithful(context, hallucinatedAnswer))
                .as("The evaluator should detect unsupported information")
                .isFalse();
    }

    @Test
    void shouldAcceptRelevantAnswer() {

        var question = "How many days do customers have to return a product?";

        var answer = "Customers can return eligible products within 30 calendar days after delivery.";

        assertThat(answerRelevanceService.isRelevant(question, answer))
                .as("The answer should address the question")
                .isTrue();
    }

    @Test
    void shouldRejectIrrelevantAnswer() {

        var question = "How many days do customers have to return a product?";

        var answer = "Products must be unused, undamaged, and returned in their original packaging.";

        assertThat(answerRelevanceService.isRelevant(question, answer))
                .as("The answer should not be considered relevant")
                .isFalse();
    }

    @Test
    void shouldEvaluateCompleteRagPipeline() {

        var question = "How many days do customers have to return a product?";

        var result = evaluationService.evaluate(question);

        System.out.println("\nRAG Evaluation:");
        System.out.println("Question: " + result.question());
        System.out.println("Answer: " + result.answer());
        System.out.println("Retrieval: " + result.retrievalSuccessful());
        System.out.println("Faithfulness: " + result.faithful());
        System.out.println("Answer Relevance: " + result.answerRelevant());
        System.out.println("Overall: " + result.overall());

        assertThat(result.retrievalSuccessful()).isTrue();
        assertThat(result.faithful()).isTrue();
        assertThat(result.answerRelevant()).isTrue();
        assertThat(result.overall()).isTrue();
    }

    @Test
    void shouldAnswerUsingMultiQueryRetrieval() {

        String question = "What is the deadline for sending a product back?";

        String context = knowledgeService.retrieveContext(question);

        System.out.println("===== MULTI-QUERY CONTEXT =====");
        System.out.println(context);

        assertThat(context).isNotBlank();
        assertThat(context).contains("30 calendar days");
        assertThat(context).contains("return-policy.md");
    }

}
