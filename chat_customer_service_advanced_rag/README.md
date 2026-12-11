# Customer Service Advanced RAG

Reusable Retrieval-Augmented Generation (RAG) components for the Spring AI
customer-service examples.

This Maven module loads Markdown policy documents, splits and embeds their
content, searches a vector store, and verifies that retrieved passages actually
answer the user's question. It is a library module: it provides no standalone
HTTP server or executable entry point.

## Features

- Loads policy documents from `classpath*:knowledge/*.md`
- Splits documents with Spring AI's `TokenTextSplitter`
- Creates embeddings through the Google GenAI embedding model
- Stores vectors in Spring AI's in-memory `SimpleVectorStore`
- Searches the top three chunks with a minimum similarity of `0.55`
- Uses a chat model as an additional relevance filter
- Builds prompt-ready context containing each document's source
- Supports SHA-256 fingerprint manifests for persistent vector-store reuse
- Includes unit and end-to-end RAG evaluation tests

## Requirements

- Java 25
- Maven
- A Google GenAI API key for embeddings
- An OpenAI-compatible chat endpoint for the relevance and answer evaluations

## RAG pipeline

1. `KnowledgeIngestionService` reads all Markdown files under
   `src/main/resources/knowledge`.
2. `RagChunkingConfiguration` splits each document into chunks of up to 300
   tokens, with a minimum chunk size of 100 characters.
3. `RagVectorStoreConfiguration` converts chunks to embeddings with
   `googleGenAiTextEmbedding` and stores them in `SimpleVectorStore`.
4. `KnowledgeSearchService` performs a similarity search with `topK=3` and
   `similarityThreshold=0.55`.
5. `KnowledgeRelevanceService` asks a chat model whether each chunk directly
   answers the question. It accepts only an exact `YES` response.
6. `KnowledgeContextBuilder` formats the accepted chunks with their source
   metadata. An empty string is returned when no passage is relevant.

The ingestion operation is explicit. Call
`KnowledgeIngestionService.ingestDocuments()` after application startup or
before the first search in tests.

```java
KnowledgeService knowledgeService;
KnowledgeIngestionService ingestionService;

ingestionService.ingestDocuments();
String context = knowledgeService.retrieveContext(
        "How many days do customers have to return a product?");
```

## Configuration

Copy [.env.exemple](./.env.exemple) to `.env` and set the required values:

```dotenv
OPENAI_ENDPOINT=https://generativelanguage.googleapis.com/v1beta/openai/
OPENAI_API_KEY=...
OPENAI_MODEL=gemini-...
GEMINI_API_KEY=...
GEMINI_EMBEDDING_MODEL=gemini-embedding-001
```

The test application imports the environment file and maps the values to Spring
AI properties in [application.yml](./src/test/resources/application.yml):

```properties
spring.ai.openai.base-url=${OPENAI_ENDPOINT}
spring.ai.openai.api-key=${OPENAI_API_KEY}
spring.ai.openai.chat.model=${OPENAI_MODEL}
spring.ai.google.genai.embedding.api-key=${GEMINI_API_KEY}
spring.ai.google.genai.embedding.text.model=${GEMINI_EMBEDDING_MODEL}
```

The current embedding setup uses `gemini-embedding-001`, which produces
3,072-dimensional vectors by default.

> Changing embedding models requires rebuilding the vector store. Embeddings
> produced by different models are not directly comparable.

## Spring configuration

Import `RagAllConfiguration` from a Spring application:

```java
@Import(RagAllConfiguration.class)
@Configuration
class ApplicationConfiguration {
}
```

The configuration registers:

- `SimpleVectorStore`
- `TokenTextSplitter`
- `KnowledgeIngestionService`
- `KnowledgeManifestService`
- `KnowledgeSearchService`
- `KnowledgeRelevanceService`
- `KnowledgeContextBuilder`
- `KnowledgeService`

## Vector-store lifecycle

`SimpleVectorStore` is in memory. Re-ingest documents after every application
restart unless the consuming application restores a saved store.

The workflow module demonstrates persistent reuse:

1. It calculates fingerprints for every knowledge file.
2. It loads `data/knowledge-vector-store.json` when the vector store and manifest
   match.
3. It rebuilds and saves the vector store when files or the index are missing or
   changed.

See [RagModuleConfiguration](../chat_customer_service_advanced_workflow/src/main/java/com/ilucatero/springai/chat_cs_adv/config/RagModuleConfiguration.java)
for the complete example.

## Knowledge files

The included documents cover:

- [Delivery policy](./src/main/resources/knowledge/delivery-policy.md)
- [Refund policy](./src/main/resources/knowledge/refund-policy.md)
- [Return policy](./src/main/resources/knowledge/return-policy.md)

To add knowledge:

1. Add or replace a `.md` file in `src/main/resources/knowledge`.
2. Rebuild or re-ingest the vector store.
3. Add retrieval and answer evaluation cases for the new policy.

## Tests

Run the module tests from the repository root:

```bash
mvn -pl chat_customer_service_advanced_rag -am test
```

The test suite covers:

- Markdown loading, splitting, embedding, and storage
- SHA-256 knowledge fingerprints
- Chunk search and similarity filtering
- Direct relevance classification
- Prompt context formatting
- Answer generation with relevant and missing knowledge
- Retrieval `Recall@3`, `MRR`, and per-document expected-source checks

Tests that invoke chat or embedding models require valid values in `.env`.

## Example consumer

The
[`chat_customer_service_advanced_workflow` module](../chat_customer_service_advanced_workflow)
demonstrates importing this RAG module into a complete Spring application.
