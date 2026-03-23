# Building Production-Ready AI Agents in Java with Spring AI and Amazon Bedrock

> **🚧 Work in Progress** — This repo is under active development. APIs and structure may change.

A reference implementation for building production-ready AI agents in Java using [Spring AI](https://spring.io/projects/spring-ai) and [Amazon Bedrock](https://aws.amazon.com/bedrock/). Features RAG via Bedrock Knowledge Base, tool calling, streaming responses, and persistent conversation memory — powered by Claude Sonnet 4.

## Tech Stack

- Spring Boot 3.5.0
- Spring AI 1.1.2 (Bedrock Converse API)
- Model: Claude Sonnet 4 via Amazon Bedrock
- Amazon Bedrock Knowledge Base (RAG)
- H2 Database (file-based) for chat memory
- Java 21

## Architecture

```
User prompt
    │
    ▼
┌──────────────────────────────┐
│  ChatController              │
└──────────┬───────────────────┘
           ▼
┌──────────────────────────────┐
│  ChatService                 │
└──────────┬───────────────────┘
           ▼
┌──────────────────────────────┐
│  ChatClient with Advisors    │
│  ┌────────────────────────┐  │
│  │ 1. Memory Advisor      │  │  ← last 20 messages from H2
│  │ 2. RAG Advisor         │  │  ← top 5 chunks from Knowledge Base
│  └────────────────────────┘  │
│  ┌────────────────────────┐  │
│  │ Tools                  │  │  ← DateTimeTool, PricingCalculatorTool
│  └────────────────────────┘  │
└──────────┬───────────────────┘
           ▼
┌──────────────────────────────┐
│  Bedrock (Claude Sonnet 4)   │  ← generates response with context
└──────────────────────────────┘
```

## Prerequisites

- Java 21+
- Maven 3.9+
- AWS account with:
  - Amazon Bedrock model access enabled in your target region
  - A Bedrock Knowledge Base created and synced with at least one data source
- AWS credentials configured (via environment variables, `.env` file, or AWS CLI)

## Getting Started

1. Clone the repository
2. Copy `.env.example` to `.env` and add your AWS credentials:
   ```bash
   cp .env.example .env
   ```
3. Update the Knowledge Base ID in `ChatClientConfig.java` to match your own
4. Run the application:
   ```bash
   ./mvnw spring-boot:run
   ```
5. Open the UI at http://localhost:8081

## API Endpoint

### Streaming (SSE)
```bash
curl -X POST http://localhost:8081/invocations/stream \
  -H "Content-Type: application/json" \
  -d '{"prompt": "What does the document say about unicorn care?"}' \
  --no-buffer
```

## Project Structure

```
src/main/
├── java/com/varshadas/bedrock/
│   ├── config/
│   │   └── ChatClientConfig.java    # ChatClient, memory, RAG & vector store setup
│   ├── controller/
│   │   └── ChatController.java      # Streaming REST endpoint
│   ├── service/
│   │   └── ChatService.java         # Chat logic using ChatClient
│   ├── tool/
│   │   ├── DateTimeTool.java        # Date/time utilities for the model
│   │   └── PricingCalculatorTool.java # Unicorn rental pricing calculator
│   └── BedrockApplication.java
├── resources/
│   ├── schema/
│   │   └── schema-h2db.sql          # Chat memory table DDL
│   ├── static/                      # Chat UI (HTML/JS/CSS)
│   └── application.properties
```

## Features

### RAG — Bedrock Knowledge Base

Documents are managed entirely through the Bedrock Knowledge Base (e.g. synced from S3). This agent only reads from it.

- Uses `BedrockKnowledgeBaseVectorStore` with semantic search (top 5 results, 0.5 similarity threshold)
- `QuestionAnswerAdvisor` automatically retrieves relevant chunks and injects them into the prompt
- To use a different Knowledge Base, update the ID in `ChatClientConfig`

### Tool Calling

The agent can invoke tools during a conversation to perform actions beyond text generation:

- **DateTimeTool** — get current date/time, calculate hours until a future date, resolve relative day references ("this Saturday")
- **PricingCalculatorTool** — list rental packages, calculate detailed cost breakdowns

### Chat Memory

Conversation history is stored in a file-based H2 database using Spring AI's JDBC chat memory. Each user gets their own conversation thread keyed by username.

- `MessageWindowChatMemory` retains the last 20 messages
- Data persists across server restarts (file-based H2 at `/tmp/chatmemory`)
- H2 console available at http://localhost:8081/h2-console (see `application.properties` for credentials)

## Deploying to Bedrock AgentCore (WIP)

AgentCore deployment code lives on the [`feature/agentcore-deploy`](../../tree/feature/agentcore-deploy) branch. It adds:
- `InvocationService.java` — AgentCore invocation handler
- `Dockerfile` — multi-stage ARM64 build
- `deploy-agentcore.sh` — automated deployment script

## License

This project is licensed under the MIT-0 License. See the [LICENSE](LICENSE) file.
