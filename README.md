# JavaGenAiApp

A Spring Boot 3.x + Spring AI conversational chat POC with session history, SSE streaming, and health monitoring.

## Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant UI as Browser (chat.html / chat.js)
    participant RL as RateLimitInterceptor<br/>(Bucket4j – 10 req/min)
    participant CC as ChatController
    participant CS as ChatService
    participant HC as HealthController
    participant HS as HealthService
    participant SA as SpringAiAdapter<br/>(AiProvider port)
    participant OA as OpenAI API

    %% ── Startup ──────────────────────────────────────────────
    Note over UI: Page load – generate UUID sessionId

    UI->>HS: GET /api/health (poll every 30 s)
    HS->>SA: isHealthy()
    SA->>OA: POST /v1/chat/completions (ping)
    OA-->>SA: 200 OK
    SA-->>HS: true
    HS-->>UI: { "status":"UP", "aiProvider":"UP" }
    UI->>UI: Set indicator dot green

    %% ── Send a chat message (non-streaming) ──────────────────
    User->>UI: Type message & click Send
    UI->>RL: POST /api/chat/message { message, sessionId }
    alt rate limit OK (< 10 req/min)
        RL->>CC: forward request
        CC->>CS: sendMessage(ChatRequest)
        CS->>SA: chat(userMessage, history)
        SA->>OA: POST /v1/chat/completions
        OA-->>SA: 200 { choices[0].message.content, usage }
        SA->>SA: log model / tokens / latency / estimatedCostUsd
        SA-->>CS: aiResponseText
        CS->>CS: append user + AI messages to ConversationSession
        CS-->>CC: ChatResponse { response, sessionId, aiGenerated:true }
        CC-->>UI: 200 OK ChatResponse
        UI->>UI: Render AI bubble
    else rate limit exceeded
        RL-->>UI: 429 Too Many Requests (Retry-After: 60)
        UI->>UI: Show error toast
    end

    %% ── SSE streaming alternative ─────────────────────────────
    Note over UI,OA: Optional streaming path (EventSource)
    User->>UI: Open SSE stream
    UI->>CC: GET /api/chat/stream?sessionId=…&message=…
    CC->>CS: streamMessage(sessionId, userMessage)
    CS->>SA: streamChat(userMessage, history)
    SA->>OA: POST /v1/chat/completions (stream:true)
    loop Each token chunk
        OA-->>SA: SSE data chunk
        SA-->>CS: Flux<String> token
        CS-->>CC: Flux<String>
        CC-->>UI: SSE event: name=token, data=<token>
    end
    OA-->>SA: [DONE]
    CC-->>UI: SSE event: name=done, data=[DONE]

    %% ── Conversation history ──────────────────────────────────
    User->>UI: Click "Load History"
    UI->>CC: GET /api/chat/history/{sessionId}
    CC->>CS: getHistory(sessionId)
    CS-->>CC: ChatHistoryResponse { sessionId, messages[] }
    CC-->>UI: 200 OK ChatHistoryResponse
    UI->>UI: Render full message list

    %% ── Session reset ─────────────────────────────────────────
    User->>UI: Click "New Session"
    UI->>CC: DELETE /api/chat/session/{sessionId}
    CC->>CS: resetSession(sessionId)
    CS->>CS: session.reset() → clear messages list
    CS-->>CC: void
    CC-->>UI: 204 No Content
    UI->>UI: Generate new UUID sessionId, clear DOM

    %% ── AI provider goes down ─────────────────────────────────
    Note over HS,OA: Provider becomes unreachable
    UI->>HS: GET /api/health (next 30 s poll)
    HS->>SA: isHealthy()
    SA->>OA: POST /v1/chat/completions (ping)
    OA-->>SA: timeout / error
    SA-->>HS: false
    HS-->>UI: { "status":"DEGRADED", "aiProvider":"DOWN" }
    UI->>UI: Set indicator dot red
```

## Architecture

```
Browser
  └── GET /           → UiController → chat.html (Thymeleaf)
  └── POST /api/chat/message    ─┐
  └── GET  /api/chat/stream      ├── RateLimitInterceptor (Bucket4j)
  └── GET  /api/chat/history/:id │      └── ChatController → ChatService
  └── DELETE /api/chat/session/:id ┘              └── AiProvider (port)
  └── GET  /api/health           → HealthController → HealthService    └── SpringAiAdapter (adapter)
                                                                              └── OpenAI API
```

## Tech Stack

| Layer | Technology |
|---|---|
| Runtime | Java 21, Spring Boot 3.5.x |
| AI client | Spring AI 1.0.0-M6 (OpenAI) |
| Conversation memory | LangChain4j 0.36.2 |
| Rate limiting | Bucket4j 8.10.1 (in-memory) |
| UI | Thymeleaf + vanilla JS (SSE via `EventSource`) |
| Tests | JUnit 5, Mockito, WireMock Spring Boot 3.1.0 |

## Running Locally

```bash
export SPRING_AI_OPENAI_API_KEY=sk-...
mvn spring-boot:run
# Open http://localhost:8080
```

## Running Tests

```bash
mvn test                   # unit + integration (WireMock, no live key needed)
mvn test -P smoke          # smoke tests (requires SPRING_AI_OPENAI_API_KEY)
```

## Knowledge base (RAG)

The assistant answers questions about your organisation from documents in [`knowledge-base/`](knowledge-base/README.md) and cites them as sources.

```bash
ollama pull qwen3.5            # chat model
ollama pull nomic-embed-text   # embedding model for the knowledge base
cp ~/Documents/policy.pdf knowledge-base/
mvn spring-boot:run            # documents are indexed in the background at startup
curl -s localhost:8080/api/health   # knowledgeBase.state: LOADING → READY
```

- Formats: PDF, DOCX, Markdown, TXT, up to 20 MB each. Changing the folder needs a restart.
- Document content is processed by local Ollama models only. If `ai.chat.provider` is not `ollama`, the knowledge base turns itself off.
- Answers that use documents carry `sources` (REST) or a `sources` SSE event (streaming).
- Evaluation against real Ollama: `mvn test -Psmoke -DragEval=true -Dtest=RagEvalSmokeTest`

Design docs: `specs/002-rag-knowledge-base/` (spec, plan, research, contracts, quickstart).
