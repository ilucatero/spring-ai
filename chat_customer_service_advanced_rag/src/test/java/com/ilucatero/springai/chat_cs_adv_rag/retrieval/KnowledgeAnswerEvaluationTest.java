
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;
import com.ilucatero.springai.chat_cs_adv_rag.RagTestConfiguration;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;

@SpringBootTest(classes = RagTestConfiguration.class)
class KnowledgeAnswerEvaluationTest {

    @Autowired
    private KnowledgeService knowledgeService;

    @Autowired
    private KnowledgeIngestionService ingestionService;

    @Autowired
    private ChatClient.Builder chatClientBuilder;

    @BeforeEach
    void setUp() {
        ingestionService.ingestDocuments();
    }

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
}
