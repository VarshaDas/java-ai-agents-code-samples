package com.varshadas.bedrock.service;

import com.varshadas.bedrock.advisor.TokenCounterAdvisor;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Runtime model failover: calls the primary Bedrock model through a Resilience4j circuit breaker
 * and falls back to the secondary model on any failure.
 *
 * <p>Each attempt runs in its own observation, so the Jaeger trace shows a {@code harness.model.primary}
 * span (marked as error when it fails) followed by a {@code harness.model.secondary} span that contains
 * the secondary model's chat spans. When the circuit is open, Resilience4j rejects the call before the
 * primary method runs; the fallback then records a zero-length {@code harness.model.primary} span tagged
 * {@code harness.circuit.state=OPEN} so the fast-fail is still visible in the trace.
 *
 * <p>{@code simulateOutage} is a deterministic fault trigger for the demo. It fails the primary call
 * before any model is invoked, so no tokens are spent on the failed attempt.
 */
@Service
public class ModelOrchestratorService {

    public static final String CIRCUIT_BREAKER = "modelService";
    static final String SIMULATED_OUTAGE = "503 Service Unavailable: Primary foundation model throttled/unreachable";

    private static final Logger log = LoggerFactory.getLogger(ModelOrchestratorService.class);

    private final ChatClient primaryChatClient;
    private final ChatClient secondaryChatClient;
    private final String primaryModel;
    private final String secondaryModel;
    private final ObservationRegistry observationRegistry;
    private final Tracer tracer;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public ModelOrchestratorService(
            @Qualifier("primaryChatClient") ChatClient primaryChatClient,
            @Qualifier("secondaryChatClient") ChatClient secondaryChatClient,
            @Value("${app.models.primary}") String primaryModel,
            @Value("${app.models.secondary}") String secondaryModel,
            ObservationRegistry observationRegistry,
            Tracer tracer,
            CircuitBreakerRegistry circuitBreakerRegistry) {
        this.primaryChatClient = primaryChatClient;
        this.secondaryChatClient = secondaryChatClient;
        this.primaryModel = primaryModel;
        this.secondaryModel = secondaryModel;
        this.observationRegistry = observationRegistry;
        this.tracer = tracer;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    /** Result of one orchestrated call. {@code fallbackReason} is null on the primary path. */
    public record ModelResult(String answer, String modelPath, String model, String fallbackReason, int tokensUsed) {}

    @CircuitBreaker(name = CIRCUIT_BREAKER, fallbackMethod = "callSecondaryModel")
    public ModelResult callPrimaryModel(String prompt, boolean simulateOutage) {
        return observedPrimaryCall(prompt, simulateOutage);
    }

    /**
     * Demo contrast: the same primary call and simulated outage, but no circuit breaker and no fallback,
     * so a failure reaches the caller. It does not touch the {@code modelService} circuit.
     */
    public ModelResult callPrimaryWithoutFallback(String prompt, boolean simulateOutage) {
        return observedPrimaryCall(prompt, simulateOutage);
    }

    private ModelResult observedPrimaryCall(String prompt, boolean simulateOutage) {
        return Observation.createNotStarted("harness.model.primary", observationRegistry)
                .lowCardinalityKeyValue("harness.model", primaryModel)
                .lowCardinalityKeyValue("harness.simulate_outage", String.valueOf(simulateOutage))
                .observe(() -> {
                    if (simulateOutage) {
                        throw new RuntimeException(SIMULATED_OUTAGE);
                    }
                    return ask(primaryChatClient, prompt, "primary", primaryModel, null);
                });
    }

    /** Resilience4j fallback: same parameters as {@link #callPrimaryModel} plus the failure. */
    public ModelResult callSecondaryModel(String prompt, boolean simulateOutage, Throwable t) {
        String reason = t.getClass().getSimpleName();
        if (t instanceof CallNotPermittedException) {
            // The circuit is open, so the primary method never ran. Record the rejected call as its own span.
            var rejected = Observation.createNotStarted("harness.model.primary", observationRegistry)
                    .lowCardinalityKeyValue("harness.model", primaryModel)
                    .lowCardinalityKeyValue("harness.circuit.state", "OPEN")
                    .start();
            rejected.error(t);
            rejected.stop();
            log.warn("Circuit '{}' is OPEN: skipping primary model {}, routing to secondary {}",
                    CIRCUIT_BREAKER, primaryModel, secondaryModel);
        } else {
            log.warn("Primary model {} failed ({}: {}), failing over to secondary {}",
                    primaryModel, reason, t.getMessage(), secondaryModel);
        }

        var currentSpan = tracer.currentSpan(); // the HTTP request span, so the whole trace is searchable
        if (currentSpan != null) {
            currentSpan.tag("harness.fallback.used", "true");
            currentSpan.tag("harness.fallback.reason", reason);
        }

        return Observation.createNotStarted("harness.model.secondary", observationRegistry)
                .lowCardinalityKeyValue("harness.model", secondaryModel)
                .lowCardinalityKeyValue("harness.fallback.used", "true")
                .lowCardinalityKeyValue("harness.fallback.reason", reason)
                .observe(() -> ask(secondaryChatClient, prompt, "secondary-fallback", secondaryModel, reason));
    }

    /** Current state of the {@code modelService} circuit: CLOSED, OPEN or HALF_OPEN. */
    public String circuitState() {
        return circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER).getState().name();
    }

    /** Demo only: puts the circuit back to CLOSED with empty metrics, so each capture starts the same way. */
    public void resetCircuit() {
        circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER).reset();
    }

    private ModelResult ask(ChatClient chatClient, String prompt, String path, String model, String fallbackReason) {
        var counter = new TokenCounterAdvisor();
        String answer = chatClient.prompt()
                .user(prompt)
                .advisors(spec -> spec.advisors(counter))
                .call()
                .content();
        return new ModelResult(answer, path, model, fallbackReason, counter.getTotalTokens());
    }
}
