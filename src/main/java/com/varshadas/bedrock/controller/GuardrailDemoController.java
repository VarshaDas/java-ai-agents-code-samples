package com.varshadas.bedrock.controller;

import com.varshadas.bedrock.advisor.TokenCounterAdvisor;
import com.varshadas.bedrock.config.GuardrailConfig;
import com.varshadas.bedrock.config.GuardrailConfig.BedrockGuardrailSettings;
import io.micrometer.tracing.Tracer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.*;

/**
 * REST endpoints for the input-governance demo.
 *
 * <ul>
 *   <li>{@code POST /demo/chat/guarded}: Layer 1, in-JVM {@code SafeGuardAdvisor}.</li>
 *   <li>{@code POST /demo/chat/bedrock-guarded}: Layer 2, Amazon Bedrock Guardrail on the Converse call.
 *       A block is detected from {@code finishReason=guardrail_intervened} (Bedrock's stopReason) or the
 *       guardrail's blocked-message prefix. Without {@code app.guardrail.bedrock.id} the response reports
 *       {@code guardrailApplied=false}, so the demo never claims protection it does not have.</li>
 * </ul>
 *
 * <p>Both tag the HTTP request span with {@code harness.guardrail.layer} and {@code harness.guardrail.blocked},
 * so blocked and allowed requests can be searched in Jaeger.
 */
@RestController
@RequestMapping("/demo/chat")
@CrossOrigin(origins = "*")
public class GuardrailDemoController {

    private final ChatClient inJvmGuardedClient;
    private final ChatClient bedrockGuardedClient;
    private final Tracer tracer;
    private final BedrockGuardrailSettings bedrockGuardrail;

    public GuardrailDemoController(@Qualifier("inJvmGuardedClient") ChatClient inJvmGuardedClient,
                                   @Qualifier("bedrockGuardedClient") ChatClient bedrockGuardedClient,
                                   Tracer tracer,
                                   BedrockGuardrailSettings bedrockGuardrail) {
        this.inJvmGuardedClient = inJvmGuardedClient;
        this.bedrockGuardedClient = bedrockGuardedClient;
        this.tracer = tracer;
        this.bedrockGuardrail = bedrockGuardrail;
    }

    public record GuardRequest(String message) {}

    public record GuardResponse(String response, boolean blocked, String layer, boolean guardrailApplied, int tokensUsed) {}

    @PostMapping("/guarded")
    public GuardResponse guarded(@RequestBody GuardRequest request) {
        var counter = new TokenCounterAdvisor();
        String content = inJvmGuardedClient.prompt()
                .user(request.message())
                .advisors(spec -> spec.advisors(counter))
                .call()
                .content();
        boolean blocked = GuardrailConfig.JVM_BLOCK_RESPONSE.equals(content);
        tag("in-jvm-safeguard", blocked);
        return new GuardResponse(content, blocked, "in-jvm-safeguard", true, counter.getTotalTokens());
    }

    @PostMapping("/bedrock-guarded")
    public GuardResponse bedrockGuarded(@RequestBody GuardRequest request) {
        var counter = new TokenCounterAdvisor();
        var chatResponse = bedrockGuardedClient.prompt()
                .user(request.message())
                .advisors(spec -> spec.advisors(counter))
                .call()
                .chatResponse();
        var result = chatResponse != null ? chatResponse.getResult() : null;
        String content = result != null ? result.getOutput().getText() : null;
        String finishReason = result != null ? result.getMetadata().getFinishReason() : null;
        boolean blocked = "guardrail_intervened".equalsIgnoreCase(finishReason)
                || (content != null && content.startsWith(GuardrailConfig.BEDROCK_BLOCK_PREFIX));
        tag("bedrock-managed", blocked);
        return new GuardResponse(content, blocked, "bedrock-managed", bedrockGuardrail.enabled(), counter.getTotalTokens());
    }

    private void tag(String layer, boolean blocked) {
        var span = tracer.currentSpan(); // the HTTP request span
        if (span != null) {
            span.tag("harness.guardrail.layer", layer);
            span.tag("harness.guardrail.blocked", String.valueOf(blocked));
        }
    }
}
