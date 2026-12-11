package com.ilucatero.springai.chat_cs_adv_rag.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeManifestService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.HybridKnowledgeSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeAnswerRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextCompressionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeEvaluationService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeFaithfulnessService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeKeywordSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeQueryExpansionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRerankingService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchService;

@Configuration
@Import({
        RagVectorStoreConfiguration.class,
        RagChunkingConfiguration.class,
        KnowledgeIngestionService.class,
        KnowledgeSearchService.class,
        KnowledgeContextBuilder.class,
        KnowledgeService.class,
        KnowledgeManifestService.class,
        KnowledgeRelevanceService.class,
        RagIndexInitializer.class,
        KnowledgeFaithfulnessService.class,
        KnowledgeAnswerRelevanceService.class,
        KnowledgeEvaluationService.class,
        KnowledgeKeywordSearchService.class,
        HybridKnowledgeSearchService.class,
        KnowledgeRerankingService.class,
        KnowledgeQueryExpansionService.class,
        KnowledgeContextCompressionService.class
})
public class RagAllConfiguration {

}
