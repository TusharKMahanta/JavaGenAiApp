# JavaGenAiApp Development Guidelines

Auto-generated from all feature plans. Last updated: 2026-11-30

## Active Technologies
- Java 21 (LTS) + Spring Boot 4.2.0. LangChain4j 1.24.1 (BOM): `langchain4j` core (new), `langchain4j-ollama` (existing), `langchain4j-document-parser-apache-tika` (new, beta; brings in PDFBox). LangGraph4j 1.9.10 `AgentExecutor` (existing). (002-rag-knowledge-base)
- In-memory vector store (`InMemoryEmbeddingStore`), rebuilt from the `rag.documents-path` folder at each startup. No database. (002-rag-knowledge-base)

- Java 21 (LTS) + Spring Boot 3.x, Spring AI (spring-ai-openai-spring-boot-starter (001-genai-springboot-poc)

## Project Structure

```text
backend/
frontend/
tests/
```

## Commands

# Add commands for Java 21 (LTS)

## Code Style

Java 21 (LTS): Follow standard conventions

## Recent Changes
- 002-rag-knowledge-base: Added Java 21 (LTS) + Spring Boot 4.2.0. LangChain4j 1.24.1 (BOM): `langchain4j` core (new), `langchain4j-ollama` (existing), `langchain4j-document-parser-apache-tika` (new, beta; brings in PDFBox). LangGraph4j 1.9.10 `AgentExecutor` (existing).

- 001-genai-springboot-poc: Added Java 21 (LTS) + Spring Boot 3.x, Spring AI (spring-ai-openai-spring-boot-starter

<!-- MANUAL ADDITIONS START -->
<!-- MANUAL ADDITIONS END -->
