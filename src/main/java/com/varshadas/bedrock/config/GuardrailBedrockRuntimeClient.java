package com.varshadas.bedrock.config;

import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeServiceClientConfiguration;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseResponse;
import software.amazon.awssdk.services.bedrockruntime.model.GuardrailConfiguration;
import software.amazon.awssdk.services.bedrockruntime.model.GuardrailTrace;

/**
 * {@link BedrockRuntimeClient} that attaches an Amazon Bedrock Guardrail to every Converse request.
 *
 * <p>Spring AI's {@code BedrockChatOptions} has no guardrail option (see spring-projects/spring-ai#1081),
 * so the guardrail is added one level lower, on the SDK's {@link ConverseRequest}. Bedrock then evaluates
 * the guardrail at the model boundary and, when it intervenes, returns {@code stopReason=guardrail_intervened}
 * with the guardrail's blocked message instead of a model answer.
 *
 * <p>Only the synchronous {@code converse} call is guarded. Streaming uses the separate async client and is
 * not covered; the guardrail demo endpoint uses {@code .call()}.
 */
class GuardrailBedrockRuntimeClient implements BedrockRuntimeClient {

    private final BedrockRuntimeClient delegate;
    private final GuardrailConfiguration guardrail;

    GuardrailBedrockRuntimeClient(BedrockRuntimeClient delegate, String guardrailId, String guardrailVersion) {
        this.delegate = delegate;
        this.guardrail = GuardrailConfiguration.builder()
                .guardrailIdentifier(guardrailId)
                .guardrailVersion(guardrailVersion)
                .trace(GuardrailTrace.ENABLED) // assessment details in the response, useful when debugging a block
                .build();
    }

    @Override
    public ConverseResponse converse(ConverseRequest request) {
        return delegate.converse(request.toBuilder().guardrailConfig(guardrail).build());
    }

    @Override
    public String serviceName() {
        return delegate.serviceName();
    }

    @Override
    public BedrockRuntimeServiceClientConfiguration serviceClientConfiguration() {
        return delegate.serviceClientConfiguration();
    }

    @Override
    public void close() {
        delegate.close();
    }
}
