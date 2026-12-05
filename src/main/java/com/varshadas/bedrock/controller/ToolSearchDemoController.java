package com.varshadas.bedrock.controller;

import com.varshadas.bedrock.advisor.TokenCounterAdvisor;
import com.varshadas.bedrock.advisor.TokenCounterAdvisor.RoundDetail;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for the Tool Search Tool demo endpoints.
 *
 * <p>Endpoints:
 * <ul>
 *   <li>{@code POST /demo/chat/all-tools} — chat with ALL tool definitions sent upfront (baseline)</li>
 *   <li>{@code POST /demo/chat/tst}        — chat with Tool Search Tool active (on-demand discovery)</li>
 *   <li>{@code GET  /demo/token-comparison} — runs the same prompt through both and compares tokens</li>
 * </ul>
 *
 * <p>Does not touch {@link ChatController} or the existing streaming endpoint.
 */
@RestController
@RequestMapping("/demo")
@CrossOrigin(origins = "*")
public class ToolSearchDemoController {

    private static final String COMPARISON_PROMPT =
            "What unicorn rental packages do you offer, and how much does the RAINBOW package cost for 3 hours? " +
            "Also, what is today's date?";

    private final ChatClient chatClientWithTST;
    private final ChatClient chatClientAllTools;

    public ToolSearchDemoController(
            @Qualifier("chatClientWithTST") ChatClient chatClientWithTST,
            @Qualifier("chatClientAllTools") ChatClient chatClientAllTools) {
        this.chatClientWithTST = chatClientWithTST;
        this.chatClientAllTools = chatClientAllTools;
    }

    /** Request body for chat endpoints. */
    public record ChatRequest(String message) {}

    /**
     * BEFORE: all 26 tool definitions are sent upfront on every request.
     * Watch the promptTokens — they'll be high.
     */
    @PostMapping("/chat/all-tools")
    public ChatResponse chatAllTools(@RequestBody ChatRequest request) {
        var counter = new TokenCounterAdvisor();

        String content = chatClientAllTools.prompt()
                .user(request.message())
                .advisors(spec -> spec.advisors(counter))
                .call()
                .content();

        return new ChatResponse(
                "all-tools",
                content,
                counter.getTotalPromptTokens(),
                counter.getTotalCompletionTokens(),
                counter.getTotalTokens(),
                counter.getLlmCallCount(),
                counter.getToolsInvoked(),
                counter.getRounds()
        );
    }

    /**
     * AFTER: only the search tool is sent initially — tools are discovered on-demand.
     * Watch the promptTokens drop and llmCalls go up.
     */
    @PostMapping("/chat/tst")
    public ChatResponse chatTST(@RequestBody ChatRequest request) {
        var counter = new TokenCounterAdvisor();

        String content = chatClientWithTST.prompt()
                .user(request.message())
                .advisors(spec -> spec.advisors(counter))
                .call()
                .content();

        return new ChatResponse(
                "tool-search-tool",
                content,
                counter.getTotalPromptTokens(),
                counter.getTotalCompletionTokens(),
                counter.getTotalTokens(),
                counter.getLlmCallCount(),
                counter.getToolsInvoked(),
                counter.getRounds()
        );
    }

    /**
     * Runs the same fixed prompt through both clients and returns a side-by-side
     * token comparison showing the savings from dynamic tool discovery.
     */
    @GetMapping("/token-comparison")
    public ComparisonResult tokenComparison() {

        // ── Run with ALL tools upfront ──
        var counterAll = new TokenCounterAdvisor();
        String answerAll = chatClientAllTools.prompt()
                .user(COMPARISON_PROMPT)
                .advisors(spec -> spec.advisors(counterAll))
                .call()
                .content();

        // ── Run with Tool Search Tool ──
        var counterTST = new TokenCounterAdvisor();
        String answerTST = chatClientWithTST.prompt()
                .user(COMPARISON_PROMPT)
                .advisors(spec -> spec.advisors(counterTST))
                .call()
                .content();

        // ── Calculate savings ──
        int totalAll = counterAll.getTotalTokens();
        int totalTST = counterTST.getTotalTokens();
        double savingsPct = totalAll > 0
                ? Math.round(((totalAll - totalTST) / (double) totalAll) * 1000.0) / 10.0
                : 0.0;

        return new ComparisonResult(
                COMPARISON_PROMPT,
                new TokenStats(
                        counterAll.getTotalPromptTokens(),
                        counterAll.getTotalCompletionTokens(),
                        totalAll,
                        counterAll.getLlmCallCount(),
                        counterAll.getToolsInvoked(),
                        counterAll.getRounds(),
                        answerAll
                ),
                new TokenStats(
                        counterTST.getTotalPromptTokens(),
                        counterTST.getTotalCompletionTokens(),
                        totalTST,
                        counterTST.getLlmCallCount(),
                        counterTST.getToolsInvoked(),
                        counterTST.getRounds(),
                        answerTST
                ),
                savingsPct
        );
    }

    // ── Response records ──

    public record ChatResponse(
            String approach,
            String answer,
            int promptTokens,
            int completionTokens,
            int totalTokens,
            int llmCalls,
            List<String> toolsInvoked,
            List<RoundDetail> rounds
    ) {}

    public record TokenStats(
            int promptTokens,
            int completionTokens,
            int totalTokens,
            int llmCalls,
            List<String> toolsInvoked,
            List<RoundDetail> rounds,
            String answer
    ) {}

    public record ComparisonResult(
            String prompt,
            TokenStats withAllTools,
            TokenStats withToolSearchTool,
            double tokenSavingsPercent
    ) {}
}
