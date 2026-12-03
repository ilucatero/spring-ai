# Customer Service RAG

Reusable Retrieval-Augmented Generation (RAG) components for the Spring AI
customer service examples.

The module loads the policy documents in `src/main/resources/knowledge`, splits
them into searchable chunks, stores embeddings in an in-memory vector store,
and retrieves relevant passages for use as prompt context.

## Features

- Loads Markdown knowledge documents from `classpath*:knowledge/*.md`
- Splits documents into chunks with `TokenTextSplitter`
- Generates embeddings with the Google GenAI text embedding model
- Stores vectors in Spring AI's `SimpleVectorStore`
- Retrieves the three most relevant results
- Filters retrieval results with a similarity threshold of `0.55`
- Adds source metadata and builds a formatted context block

## Knowledge pipeline

1. **Ingestion** - `KnowledgeIngestionService` reads the delivery, refund, and
   return policy Markdown files.
2. **Chunking** - documents are split into chunks of up to 300 tokens, while
   chunks smaller than 100 characters are avoided where possible.
3. **Embedding** - the Google GenAI embedding model converts each chunk to a
   vector.
4. **Retrieval** - `KnowledgeSearchService` searches the vector store for the
   supplied query.
5. **Context building** - `KnowledgeContextBuilder` adds each document's source
   name and text to a prompt-ready context string.

The ingestion method is intentionally explicit:
`KnowledgeIngestionService.ingestDocuments()`. Call it when an application starts
or in tests before the first search.

## Configuration

This module is a library, so it does not provide standalone application
settings or an executable entry point. Applications that consume the module
should inject `KnowledgeService` and use `retrieveContext(question)` to obtain
the prompt-ready context. `KnowledgeIngestionService` remains the explicit
entry point for loading documents.

```java
KnowledgeService knowledgeService;
String context = knowledgeService.retrieveContext("How can I return a product?");
```

A Spring Boot application that depends on this module must configure the Google
GenAI embedding model:

```properties
spring.ai.google.genai.embedding.api-key=${GEMINI_API_KEY}
spring.ai.google.genai.embedding.text.model=${GEMINI_EMBEDDING_MODEL}
```

The `chat_customer_service_advanced_workflow` module contains a complete
application example. Its [environment template](../chat_customer_service_advanced_workflow/.env.exemple)
also lists the chat model settings:

```dotenv
OPENAI_ENDPOINT=
OPENAI_API_KEY=
OPENAI_MODEL=
GEMINI_API_KEY=
GEMINI_EMBEDDING_MODEL=
```

The embedding model is configured through the `googleGenAiTextEmbedding` bean.
The current setup uses `gemini-embedding-001`, which produces 3072-dimensional
vectors by default.

## Vector store lifecycle

`SimpleVectorStore` is in memory. Its documents and embeddings are lost when
the application restarts. Re-run `ingestDocuments()` after each startup.

Changing embedding models requires re-ingestion because vectors produced by
different models are not directly comparable.

## Knowledge files

The included documents cover:

- [Delivery policy](./src/main/resources/knowledge/delivery-policy.md)
- [Refund policy](./src/main/resources/knowledge/refund-policy.md)
- [Return policy](./src/main/resources/knowledge/return-policy.md)

Add or replace Markdown files in `src/main/resources/knowledge` and re-run
ingestion to make them searchable.

## Test

From the repository root:

```bash
mvn -pl chat_customer_service_advanced_rag -am test
```

The module tests cover ingestion, chunking, similarity search, threshold
filtering, and context formatting. The workflow module also provides integration
tests that exercise document ingestion and retrieval through the Spring
application.
