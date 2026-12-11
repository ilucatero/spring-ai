
package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.ilucatero.springai.chat_cs_adv_rag.RagTestConfiguration;

@SpringBootTest(classes = RagTestConfiguration.class)
class KnowledgeQueryExpansionServiceTest {

    @Autowired
    private KnowledgeQueryExpansionService expansionService;

    @Test
    void shouldGenerateAlternativeQueries() {

        String question = "How many days do customers have to return a product?";

        var queries = expansionService.expand(question);

        System.out.println("Original question: " + question);
        queries.forEach(query -> System.out.println("Expanded query: " + query));

        assertThat(queries).isNotEmpty();
        assertThat(queries).hasSizeLessThanOrEqualTo(3);
        assertThat(queries).allMatch(query -> !query.isBlank());
    }

    @Test
    void shouldReturnEmptyListForBlankQuestion() {
        assertThat(expansionService.expand(" ")).isEmpty();
    }
}
