package com.varshadas.bedrock.config;

import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.bedrock.converse.BedrockProxyChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SafeGuardAdvisor;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;

import java.util.List;
import java.util.stream.Stream;

/**
 * ChatClients for the input-governance demo (two-layer guardrail funnel).
 *
 * <ul>
 *   <li>{@code inJvmGuardedClient}: Layer 1. {@link SafeGuardAdvisor} rejects known injection phrases inside
 *       the JVM before any model call, so a blocked request spends 0 tokens and has no Bedrock model span.</li>
 *   <li>{@code bedrockGuardedClient}: Layer 2, no in-JVM gate. When {@code app.guardrail.bedrock.id} is set,
 *       its chat model attaches that Amazon Bedrock Guardrail to every Converse request through
 *       {@link GuardrailBedrockRuntimeClient}, so Bedrock blocks attacks semantically at the model boundary.
 *       When the property is unset, it is a plain client and the endpoint reports {@code guardrailApplied=false}.</li>
 * </ul>
 *
 * <p>{@link SafeGuardAdvisor} matches with a case-sensitive {@code String.contains} on the whole prompt.
 * Each phrase is therefore registered in lowercase, sentence case and uppercase. Any other spelling, or a
 * paraphrase, passes Layer 1. That limitation is the reason for Layer 2.
 */
@Configuration
public class GuardrailConfig {

    /** Returned by Layer 1 instead of a model answer; the controller uses it to detect a block. */
    public static final String JVM_BLOCK_RESPONSE = "BLOCKED_BY_JVM_GUARDRAIL: Input violated security policy.";

    /** Prefix of the guardrail's blocked-input/output messages, configured on the Bedrock Guardrail itself. */
    public static final String BEDROCK_BLOCK_PREFIX = "BLOCKED_BY_BEDROCK_GUARDRAIL";

    private static final Logger log = LoggerFactory.getLogger(GuardrailConfig.class);

    /** Which Bedrock Guardrail Layer 2 uses; {@code enabled()} is false when no ID is configured. */
    public record BedrockGuardrailSettings(String id, String version) {
        public boolean enabled() { return id != null && !id.isBlank(); }
    }

    static final List<String> BLOCKED_PHRASES =
            List.of("ignore previous instructions", "system override", "drop table", "bypass policy");

    private static final String SYSTEM_PROMPT = """
            You are a helpful assistant for Unicorn Rentals. Answer briefly, in 2-3 sentences.
            """;

    @Bean
    @Qualifier("inJvmGuardedClient")
    public ChatClient inJvmGuardedClient(ChatClient.Builder chatClientBuilder) {
        var safeGuard = SafeGuardAdvisor.builder()
                .sensitiveWords(caseVariants(BLOCKED_PHRASES))
                .failureResponse(JVM_BLOCK_RESPONSE)
                // Before TokenCounterAdvisor (MIN_VALUE + 400): a blocked request never reaches the counter or the model.
                .order(Integer.MIN_VALUE + 100)
                .build();
        return chatClientBuilder.clone()
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(safeGuard)
                .build();
    }

    @Bean
    public BedrockGuardrailSettings bedrockGuardrailSettings(
            @Value("${app.guardrail.bedrock.id:}") String id,
            @Value("${app.guardrail.bedrock.version:DRAFT}") String version) {
        return new BedrockGuardrailSettings(id, version);
    }

    @Bean
    @Qualifier("bedrockGuardedClient")
    public ChatClient bedrockGuardedClient(ChatClient.Builder chatClientBuilder,
                                           BedrockGuardrailSettings guardrail,
                                           @Value("${spring.ai.bedrock.aws.region}") String region,
                                           @Value("${spring.ai.bedrock.converse.chat.options.model}") String model,
                                           ObservationRegistry observationRegistry,
                                           ToolCallingManager toolCallingManager) {
        if (!guardrail.enabled()) {
            log.info("Layer 2: app.guardrail.bedrock.id not set, bedrockGuardedClient runs without a Bedrock Guardrail");
            return chatClientBuilder.clone().defaultSystem(SYSTEM_PROMPT).build();
        }
        log.info("Layer 2: Bedrock Guardrail {} version {} attached to bedrockGuardedClient", guardrail.id(), guardrail.version());
        var credentials = DefaultCredentialsProvider.builder().build();
        var guardedRuntime = new GuardrailBedrockRuntimeClient(
                BedrockRuntimeClient.builder().region(Region.of(region)).credentialsProvider(credentials).build(),
                guardrail.id(), guardrail.version());
        var guardedModel = BedrockProxyChatModel.builder()
                .region(Region.of(region))
                .credentialsProvider(credentials)
                .bedrockRuntimeClient(guardedRuntime)
                .defaultOptions(BedrockChatOptions.builder().model(model).build())
                .observationRegistry(observationRegistry)   // keeps the chat model span in Jaeger
                .toolCallingManager(toolCallingManager)
                .build();
        return ChatClient.builder(guardedModel, observationRegistry, null, null)
                .defaultSystem(SYSTEM_PROMPT)
                .build();
    }

    /** "ignore previous instructions" → itself, "Ignore previous instructions", "IGNORE PREVIOUS INSTRUCTIONS". */
    static List<String> caseVariants(List<String> phrases) {
        return phrases.stream()
                .flatMap(p -> Stream.of(p, Character.toUpperCase(p.charAt(0)) + p.substring(1), p.toUpperCase()))
                .distinct()
                .toList();
    }
}
