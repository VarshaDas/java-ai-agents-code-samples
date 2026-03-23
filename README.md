# Spring AI Chat + RAG Sample for AWS Amazon Bedrock

This sample demonstrates how to build a chat application with RAG (Retrieval-Augmented Generation) using [Spring AI](https://spring.io/projects/spring-ai) and [Amazon Bedrock](https://aws.amazon.com/bedrock/). It features streaming chat with conversation memory backed by H2, document retrieval from a Bedrock Knowledge Base, and deployment to [Amazon Bedrock AgentCore](https://docs.aws.amazon.com/bedrock/latest/userguide/agentcore.html).

## Tech Stack

- Spring Boot 3.5.0
- Spring AI 1.1.2 (Bedrock Converse API)
- Spring AI AgentCore Starter 1.0.0-RC5
- Model: `apac.anthropic.claude-sonnet-4-20250514-v1:0` (ap-south-1)
- Amazon Bedrock Knowledge Base for RAG
- H2 Database (file-based) for chat memory
- Java 21

## Architecture

```
User prompt
    │
    ▼
┌──────────────────────────────────────────┐
│  ChatController (local)                  │
│  — or —                                  │
│  InvocationService (AgentCore)           │
└──────────┬───────────────────────────────┘
           ▼
┌──────────────────────────────┐
│  ChatService                 │
└──────────┬───────────────────┘
           ▼
┌──────────────────────────────┐
│  ChatClient with Advisors    │
│  ┌────────────────────────┐  │
│  │ 1. Memory Advisor      │  │  ← injects last 20 messages from H2
│  │ 2. RAG Advisor         │  │  ← retrieves top 5 chunks from KB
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
  - Amazon Bedrock model access enabled in `ap-south-1`
  - A Bedrock Knowledge Base created and synced with at least one data source
- AWS credentials configured (via environment variables, `.env` file, or AWS CLI)
- For AgentCore deployment: [Finch](https://github.com/runfinch/finch) or Docker

## Getting Started (Local)

1. Clone the repository
2. Copy `.env.example` to `.env` and add your AWS credentials:
   ```bash
   cp .env.example .env
   ```
   Set the following values:
   ```
   AWS_ACCESS_KEY_ID=your_access_key_here
   AWS_SECRET_ACCESS_KEY=your_secret_key_here
   ```
3. Update the Knowledge Base ID in `ChatClientConfig.java` if different from the default
4. Run the application:
   ```bash
   ./mvnw spring-boot:run
   ```
5. Open the UI at http://localhost:8081

## API Endpoint

### Streaming (SSE)
Returns tokens as they are generated using Server-Sent Events. Every request automatically retrieves relevant context from the Knowledge Base before answering:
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
│   │   └── ChatController.java      # Streaming REST endpoint (local dev)
│   ├── service/
│   │   ├── ChatService.java         # Chat logic using ChatClient
│   │   └── InvocationService.java   # AgentCore entry point (@AgentCoreInvocation)
│   └── BedrockApplication.java
├── resources/
│   ├── schema/
│   │   └── schema-h2db.sql          # Chat memory table DDL
│   ├── static/
│   │   ├── index.html               # Chat UI
│   │   ├── app.js                   # App entry point
│   │   ├── auth.js                  # Username auth handling
│   │   ├── chat.js                  # Chat logic & streaming
│   │   ├── config.js                # Frontend config loader
│   │   ├── config.json              # Frontend configuration
│   │   └── styles.css               # UI styles
│   └── application.properties
├── Dockerfile                       # Multi-stage ARM64 build for AgentCore
└── deploy-agentcore.sh              # Deployment script
```

## RAG — Bedrock Knowledge Base

Documents are managed entirely through the Bedrock Knowledge Base (e.g. synced from S3). This application only reads from it — no document upload or deletion is done in code.

- Vector store is configured manually in `ChatClientConfig` using `BedrockKnowledgeBaseVectorStore`
- Uses semantic search with top 5 results and a 0.5 similarity threshold
- The `QuestionAnswerAdvisor` automatically retrieves relevant chunks and injects them into the prompt

To use a different Knowledge Base, update the ID in `ChatClientConfig.vectorStore()`.

## Chat Memory

Conversation history is stored in a file-based H2 database using Spring AI's JDBC chat memory repository. Each user gets their own conversation thread keyed by username.

- Memory is configured in `ChatClientConfig` using `MessageWindowChatMemory` (last 20 messages)
- Data persists across server restarts (file-based H2 at `~/chatmemory`)
- Browse the database at http://localhost:8081/h2-console
  - JDBC URL: `jdbc:h2:file:~/chatmemory`
  - Username: `varsha`
  - Password: `12345`

## Deploy to Bedrock AgentCore

The app can be deployed to [Amazon Bedrock AgentCore](https://docs.aws.amazon.com/bedrock/latest/userguide/agentcore.html) as a managed agent runtime. The `InvocationService` class handles AgentCore's invocation protocol via the `@AgentCoreInvocation` annotation.

### Step 1: Create ECR Repository
```bash
aws ecr create-repository --repository-name bedrock-chat-rag --region us-east-1
```

### Step 2: Login to ECR
```bash
aws ecr get-login-password --region us-east-1 \
  | finch login --username AWS --password-stdin \
  154121686401.dkr.ecr.us-east-1.amazonaws.com
```

### Step 3: Build & Push ARM64 Image
```bash
finch build --platform linux/arm64 \
  -t 154121686401.dkr.ecr.us-east-1.amazonaws.com/bedrock-chat-rag:agentcore .

finch push 154121686401.dkr.ecr.us-east-1.amazonaws.com/bedrock-chat-rag:agentcore
```

### Step 4: Create AgentCore Runtime
```bash
ACCOUNT_ID=154121686401
AWS_REGION=us-east-1
ECR_URI="${ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/bedrock-chat-rag"
ROLE_ARN="arn:aws:iam::${ACCOUNT_ID}:role/bedrock-chat-rag-agentcore-role"

aws bedrock-agentcore-control create-agent-runtime \
  --agent-runtime-name bedrock-chat-rag \
  --role-arn "${ROLE_ARN}" \
  --agent-runtime-artifact "{\"containerConfiguration\":{\"containerUri\":\"${ECR_URI}:agentcore\"}}" \
  --environment-variables '{
    "SPRING_AI_BEDROCK_AWS_REGION": "ap-south-1",
    "SERVER_PORT": "8080"
  }' \
  --region ${AWS_REGION} \
  --no-cli-pager
```

### Step 5: Wait for Runtime to be Ready
```bash
RUNTIME_ID=<runtime_id_from_step_4>

aws bedrock-agentcore-control get-agent-runtime \
  --agent-runtime-id "${RUNTIME_ID}" \
  --region us-east-1 \
  --query 'status' --output text
```
Poll until status is `READY` (typically 3-5 minutes).

### Step 6: Test
```bash
ENDPOINT=<endpoint_from_get-agent-runtime>

curl -X POST ${ENDPOINT}/invocations \
  -H "Content-Type: application/json" \
  -d '{"prompt": "What are the unicorn rental prices?"}' \
  --no-buffer
```

> **Note:** You can also use the `deploy-agentcore.sh` script to automate all steps above.

## License

This library is licensed under the MIT-0 License. See the [LICENSE](LICENSE) file.
