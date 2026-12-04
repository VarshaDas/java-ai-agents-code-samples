package com.varshadas.bedrock.controller;

import com.varshadas.bedrock.service.ModelOrchestratorService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST endpoints for the runtime model failover demo.
 *
 * <ul>
 *   <li>{@code POST /demo/chat/resilient}: chat through the circuit breaker. Header
 *       {@code X-Simulate-Outage: true} makes the primary model call fail.</li>
 *   <li>{@code GET  /demo/chat/resilient/circuit}: current circuit state.</li>
 *   <li>{@code POST /demo/chat/resilient/circuit/reset}: back to CLOSED, so a capture run is repeatable.</li>
 * </ul>
 *
 * <p>The outage header and the reset endpoint are demo controls; do not expose them in production.
 */
@RestController
@RequestMapping("/demo/chat/resilient")
@CrossOrigin(origins = "*")
public class ResilientFallbackController {

    private final ModelOrchestratorService orchestrator;

    public ResilientFallbackController(ModelOrchestratorService orchestrator) {
        this.orchestrator = orchestrator;
    }

    public record ChatRequest(String message) {}

    public record ResilientResponse(
            String answer,
            String modelPath,       // "primary" or "secondary-fallback"
            String model,           // Bedrock model ID that produced the answer
            String fallbackReason,  // exception class name, null on the primary path
            String circuitState,    // CLOSED, OPEN or HALF_OPEN, read after the call
            int tokensUsed
    ) {}

    @PostMapping
    public ResilientResponse chat(@RequestBody ChatRequest request,
                                  @RequestHeader(value = "X-Simulate-Outage", defaultValue = "false") boolean simulateOutage) {
        var result = orchestrator.callPrimaryModel(request.message(), simulateOutage);
        return new ResilientResponse(result.answer(), result.modelPath(), result.model(),
                result.fallbackReason(), orchestrator.circuitState(), result.tokensUsed());
    }

    @GetMapping("/circuit")
    public Map<String, String> circuit() {
        return Map.of("circuitState", orchestrator.circuitState());
    }

    @PostMapping("/circuit/reset")
    public Map<String, String> reset() {
        orchestrator.resetCircuit();
        return Map.of("circuitState", orchestrator.circuitState());
    }
}
