# Java AI Agent Demos

> **🚧 Work in Progress**

A Spring Boot chat agent for a fictional unicorn rental company, built with [Spring AI](https://spring.io/projects/spring-ai) and [Amazon Bedrock](https://aws.amazon.com/bedrock/), plus four small demos of agent failure modes. Every request is traced in Jaeger.

**Stack:** Java 21, Spring Boot 3.5, Spring AI 1.1.2, Amazon Nova 2 Lite, Bedrock Knowledge Base (RAG), H2 (chat memory), Resilience4j, OpenTelemetry.

## Run

```bash
docker run -d --name jaeger -p 16686:16686 -p 4318:4318 jaegertracing/all-in-one   # traces: http://localhost:16686
AWS_PROFILE=<profile> ./mvnw spring-boot:run
```

- Chat UI: http://localhost:8081
- AWS credentials come from the default credential chain (SSO profile, environment variables, ...). No keys are stored in the project. For a profile created by `aws login`, first run `eval "$(aws configure export-credentials --profile <profile> --format env)"`.
- Copy `.env.example` to `.env` (git-ignored) and set `KNOWLEDGE_BASE_ID`. Optionally set `BEDROCK_GUARDRAIL_ID` for the Layer 2 guardrail demo.
- Tools run locally by default. To use an MCP tool server on port 8083, start it and run with `SPRING_PROFILES_ACTIVE=mcp`.

## Demos

| Demo | Endpoints | Shows |
|---|---|---|
| Tool overload | `POST /demo/chat/all-tools`, `/demo/chat/tst` | Sending 33 tool definitions vs. letting the model search for tools |
| Silent tool failure | `POST /demo/chat/booking-naive`, `/demo/chat/booking-hardened` | A vague tool error returns HTTP 200 with no error span; a clear contract and error fix it |
| Model failover | `POST /demo/chat/resilient`, `/demo/chat/resilient/no-fallback` | A circuit breaker falls back to a second model; without it the outage is an HTTP 503. Header `X-Simulate-Outage: true` fails the primary |
| Input guardrails | `POST /demo/chat/guarded`, `/demo/chat/bedrock-guarded` | An in-app phrase filter, then an Amazon Bedrock Guardrail for rewordings and PII |

Request body for all demos: `{"message": "..."}`. Example:

```bash
curl -s -X POST localhost:8081/demo/chat/resilient/no-fallback -H "Content-Type: application/json" \
  -H "X-Simulate-Outage: true" -d '{"message":"Hello"}'
```

Proof scripts that print the evidence and Jaeger links: `scripts/prove-silent-retry.py`, `scripts/prove-model-fallback.py`, `scripts/prove-guardrail.py`.

The main chat endpoint is `POST /invocations/stream` (SSE; the `Authorization` header value is the conversation ID).

## Tests

```bash
./mvnw test    # 24 tests, no AWS credentials needed
```

## Notes

- The `/demo` endpoints are for demos only: no authentication, open CORS, and some inject faults.
- Layer 2 uses your own Bedrock Guardrail (`BEDROCK_GUARDRAIL_ID`, `BEDROCK_GUARDRAIL_VERSION`). Leave the ID empty to run that endpoint without one.
- Spring AI 1.1.x has no tool call limit, so the demos do not cap tool calls.

## License

MIT-0. See [LICENSE](LICENSE).
