package com.ilucatero.springai.chat_cs_adv_rag.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagVectorStoreConfiguration {

    /**
     * Note : gemini-embedding-001 produit 3 072 dimensions par défaut. Si tu
     * changes de modèle d'embedding ultérieurement, il faudra réindexer tes
     * documents : les vecteurs de modèles différents ne sont pas directement
     * comparables.
     * @Qualifier("googleGenAiTextEmbedding") required because now with google model
     * Spring declares 2 beans, so now we need to specify which one we want to use here.
     */
    @Bean
    public SimpleVectorStore vectorStore(@Qualifier("googleGenAiTextEmbedding") EmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }
}
