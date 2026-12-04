package com.varshadas.bedrock.config;

import com.varshadas.bedrock.tool.dummy.DummyTools;
import org.springaicommunity.tool.search.ToolSearcher;
import org.springaicommunity.tool.search.ToolSearchToolCallAdvisor;
import org.springaicommunity.tool.searcher.LuceneToolSearcher;
import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallAdvisor;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Demo ChatClients for the Tool Search Tool demo ("Break 1").
 *
 * <ul>
 *   <li>{@code chatClientAllTools}: naive path, every tool (real + decoys) sent on every request.</li>
 *   <li>{@code chatClientWithTST}: Tool Search Tool, tools discovered on demand.</li>
 * </ul>
 *
 * <p>Key: {@code internalToolExecutionEnabled(false)} on BedrockChatOptions.
 * Bedrock handles tool execution internally by default — disabling it hands
 * control to the advisor chain so {@link ToolSearchToolCallAdvisor} can do
 * selective tool injection instead of sending all definitions upfront.
 */
@Configuration
public class ToolSearchChatClientConfig {

    private static final String DEMO_SYSTEM_PROMPT = """
            You are a helpful assistant for Unicorn Rentals.
            Answer questions about unicorn rental packages, pricing, availability, and bookings.
            Use your tools to look up information — don't guess.
            The signed-in rider is Varsha.
            """;

    /** Shared Lucene index — one instance, reused across all requests. */
    @Bean
    public ToolSearcher luceneToolSearcher() {
        return new LuceneToolSearcher();
    }

    /**
     * BEFORE: all tool definitions sent upfront on every request (baseline).
     * internalToolExecutionEnabled=false so the ToolCallAdvisor in the chain
     * controls the tool loop (not Bedrock internally).
     */
    @Bean
    @Qualifier("chatClientAllTools")
    public ChatClient chatClientAllTools(
            ChatClient.Builder chatClientBuilder,
            ToolCallbackProvider unicornTools,
            DummyTools dummyTools,
            ToolCallingManager toolCallingManager) {

        var options = BedrockChatOptions.builder()
                .internalToolExecutionEnabled(false)
                .build();

        return chatClientBuilder.clone()
                .defaultSystem(DEMO_SYSTEM_PROMPT)
                .defaultOptions(options)
                .defaultToolCallbacks(unicornTools)
                .defaultTools(dummyTools)
                // Runs the tool loop; without it, internalToolExecutionEnabled(false) means tools never execute.
                // The auto-configured ToolCallingManager carries the ObservationRegistry, so tool_call spans are exported.
                .defaultAdvisors(ToolCallAdvisor.builder().toolCallingManager(toolCallingManager).build())
                .build();
    }

    /**
     * AFTER: only the search tool sent initially — tools discovered on-demand.
     * internalToolExecutionEnabled=false hands the tool loop to
     * ToolSearchToolCallAdvisor which intercepts and injects tools selectively.
     */
    @Bean
    @Qualifier("chatClientWithTST")
    public ChatClient chatClientWithTST(
            ChatClient.Builder chatClientBuilder,
            ToolCallbackProvider unicornTools,
            DummyTools dummyTools,
            ToolSearcher luceneToolSearcher,
            ToolCallingManager toolCallingManager) {

        var options = BedrockChatOptions.builder()
                .internalToolExecutionEnabled(false)
                .build();

        var tstAdvisor = ToolSearchToolCallAdvisor.builder()
                .toolCallingManager(toolCallingManager) // observed manager → tool_call spans in Jaeger
                .toolSearcher(luceneToolSearcher)
                .maxResults(5)
                .build();

        return chatClientBuilder.clone()
                .defaultSystem(DEMO_SYSTEM_PROMPT)
                .defaultOptions(options)
                .defaultToolCallbacks(unicornTools)
                .defaultTools(dummyTools)
                .defaultAdvisors(tstAdvisor)
                .build();
    }
}
