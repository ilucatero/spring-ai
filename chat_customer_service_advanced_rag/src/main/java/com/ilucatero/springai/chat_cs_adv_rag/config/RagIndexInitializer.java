
package com.ilucatero.springai.chat_cs_adv_rag.config;

import java.io.File;

import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeIngestionService;
import com.ilucatero.springai.chat_cs_adv_rag.ingestion.KnowledgeManifestService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeKeywordSearchService;

@Configuration
public class RagIndexInitializer {

    @Bean
    ApplicationRunner knowledgeIngestionRunner(
            SimpleVectorStore vectorStore,
            KnowledgeIngestionService ingestionService,
            KnowledgeManifestService manifestService,
            KnowledgeKeywordSearchService keywordSearchService) {

        return args -> {
            var vectorFile = new File("./data/knowledge-vector-store.json");
            var manifestFile = new File("./data/knowledge-manifest.json");

            var currentFingerprints = manifestService.calculateFingerprints();

            boolean canReuseIndex = vectorFile.exists()
                    && manifestService.matches(currentFingerprints, manifestFile);

            if (canReuseIndex) {
                System.out.println(
                        "Knowledge documents unchanged. Loading existing vector store...");

                vectorStore.load(vectorFile);
            } else {
                System.out.println(
                        "Knowledge documents changed or index missing. Rebuilding vector store...");

                ingestionService.ingestDocuments();

                vectorFile.getParentFile().mkdirs();
                vectorStore.save(vectorFile);

                manifestService.save(currentFingerprints, manifestFile);

                System.out.println("Vector store and manifest saved.");
            }

            keywordSearchService.rebuildIndex();
        };
    }
}
