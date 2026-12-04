package com.varshadas.bedrock.advisor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Advisor that captures per-round tool scope and token usage across all LLM
 * calls in a single request.
 *
 * <p>For each round this records:
 * <ul>
 *   <li>Which tool names were in scope (sent to the LLM) that round</li>
 *   <li>Which tools the model actually called</li>
 *   <li>Prompt + completion tokens for that round</li>
 * </ul>
 *
 * <p>With all-tools: every round shows all tool names in scope.<br>
 * With TST: round 1 shows only [toolSearch], round 2 adds 1-5 discovered tools, etc.
 */
public class TokenCounterAdvisor implements CallAdvisor {

    private static final Logger log = LoggerFactory.getLogger(TokenCounterAdvisor.class);

    private final AtomicInteger totalPromptTokens     = new AtomicInteger(0);
    private final AtomicInteger totalCompletionTokens = new AtomicInteger(0);
    private final AtomicInteger llmCallCount          = new AtomicInteger(0);

    /** Ordered list of per-round snapshots. */
    private final List<RoundDetail> rounds = Collections.synchronizedList(new ArrayList<>());

    // ── CallAdvisor ──

    @Override public String getName()  { return "TokenCounterAdvisor"; }
    /**
     * Runs inside the tool-calling loop (ToolCallAdvisor defaults to {@code MIN_VALUE + 300}),
     * so it sees every model round and the tools actually in scope for that round.
     */
    @Override public int    getOrder() { return Integer.MIN_VALUE + 400; }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {

        int round = llmCallCount.get() + 1;

        // ── Capture tools IN SCOPE for this round ──
        List<String> toolsInScope = extractToolsInScope(request);

        log.info("[round {}] tools in scope ({}) → {}", round, toolsInScope.size(), toolsInScope);

        ChatClientResponse response = chain.nextCall(request);
        llmCallCount.incrementAndGet();

        // ── Accumulate tokens ──
        int promptTokens = 0, completionTokens = 0;
        var chatResponse = response.chatResponse();
        if (chatResponse != null && chatResponse.getMetadata() != null) {
            Usage usage = chatResponse.getMetadata().getUsage();
            if (usage != null) {
                promptTokens     = usage.getPromptTokens()     != null ? usage.getPromptTokens().intValue()     : 0;
                completionTokens = usage.getCompletionTokens() != null ? usage.getCompletionTokens().intValue() : 0;
                totalPromptTokens.addAndGet(promptTokens);
                totalCompletionTokens.addAndGet(completionTokens);
            }
        }

        // ── Capture which tools the model called this round ──
        List<String> toolsCalled = new ArrayList<>();
        if (chatResponse != null) {
            for (Generation gen : chatResponse.getResults()) {
                if (gen.getOutput() instanceof AssistantMessage msg && msg.hasToolCalls()) {
                    for (AssistantMessage.ToolCall tc : msg.getToolCalls()) {
                        toolsCalled.add(tc.name());
                        log.info("[round {}] model called → {}", round, tc.name());
                    }
                }
            }
        }

        rounds.add(new RoundDetail(round, toolsInScope, toolsCalled, promptTokens, completionTokens));
        log.info("[round {}] tokens: prompt={}, completion={}", round, promptTokens, completionTokens);

        return response;
    }

    // ── Extract tool names from the request's ChatOptions ──
    private List<String> extractToolsInScope(ChatClientRequest request) {
        ChatOptions options = request.prompt().getOptions();
        if (options instanceof ToolCallingChatOptions toolOpts) {
            var callbacks = toolOpts.getToolCallbacks();
            if (callbacks != null) {
                return callbacks.stream()
                        .map(tc -> tc.getToolDefinition().name())
                        .sorted()
                        .toList();
            }
        }
        return List.of();
    }

    // ── Accessors ──

    public int getTotalPromptTokens()     { return totalPromptTokens.get(); }
    public int getTotalCompletionTokens() { return totalCompletionTokens.get(); }
    public int getTotalTokens()           { return totalPromptTokens.get() + totalCompletionTokens.get(); }
    public int getLlmCallCount()          { return llmCallCount.get(); }
    public List<RoundDetail> getRounds()  { return List.copyOf(rounds); }

    /** All real tools actually invoked across all rounds (excludes toolSearch itself). */
    public List<String> getToolsInvoked() {
        return rounds.stream()
                .flatMap(r -> r.toolsCalled().stream())
                .filter(name -> !name.equals("toolSearch"))
                .distinct()
                .sorted()
                .toList();
    }

    // ── Per-round detail record ──

    public record RoundDetail(
            int round,
            List<String> toolsInScope,   // definitions sent to LLM this round
            List<String> toolsCalled,    // tools model actually invoked this round
            int promptTokens,
            int completionTokens
    ) {}
}
