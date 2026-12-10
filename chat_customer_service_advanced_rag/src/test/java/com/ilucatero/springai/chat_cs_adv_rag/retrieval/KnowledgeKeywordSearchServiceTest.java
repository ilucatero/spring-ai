package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class KnowledgeKeywordSearchServiceTest {

    @Autowired
    private KnowledgeKeywordSearchService keywordSearchService;

    @Test
    void shouldFindReturnPolicyUsingKeywords() {

        var results = keywordSearchService.search("30 calendar days return product");

        assertThat(results).isNotEmpty();

        assertThat(results.get(0).document().getMetadata().get("source"))
                .isEqualTo("return-policy.md");
    }

    @Test
    void shouldFindRefundPolicyUsingKeywords() {

        var results = keywordSearchService.search("refund");

        assertThat(results).isNotEmpty();

        assertThat(results.get(0).document().getMetadata().get("source"))
                .isEqualTo("refund-policy.md");
    }
}
