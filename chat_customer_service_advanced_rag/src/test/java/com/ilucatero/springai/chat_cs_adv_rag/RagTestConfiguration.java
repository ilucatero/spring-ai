package com.ilucatero.springai.chat_cs_adv_rag;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

import com.ilucatero.springai.chat_cs_adv_rag.config.RagVectorStoreConfiguration;
import com.ilucatero.springai.chat_cs_adv_rag.config.RagChunkingConfiguration;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;

@SpringBootConfiguration
@EnableAutoConfiguration
@Import({
        RagVectorStoreConfiguration.class,
        RagChunkingConfiguration.class,
        KnowledgeIngestionService.class,
        KnowledgeSearchService.class,
        KnowledgeContextBuilder.class,
        KnowledgeService.class
})
public class RagTestConfiguration {
}
