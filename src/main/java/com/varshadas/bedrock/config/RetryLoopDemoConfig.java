package com.varshadas.bedrock.config;

import com.varshadas.bedrock.tool.HardenedReservationTool;
import com.varshadas.bedrock.tool.NaiveReservationTool;
import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallAdvisor;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ChatClients for the "silent retry loop" demo.
 *
 * <p>Each client has exactly one tool, so the tool design is the only difference:
 * {@code chatClientBookingNaive} gets {@link NaiveReservationTool}, {@code chatClientBookingHardened}
 * gets {@link HardenedReservationTool}. Both run the tool loop in {@link ToolCallAdvisor} with the
 * auto-configured (observed) {@link ToolCallingManager}, so every attempt is its own span in one trace.
 * Tool exceptions are returned to the model as the tool result ({@code spring.ai.tools.throw-exception-on-error=false},
 * the default), which is what lets the naive path loop silently with HTTP 200.
 */
@Configuration
public class RetryLoopDemoConfig {

    private static final String BOOKING_SYSTEM_PROMPT = """
            You are the booking assistant for Unicorn Rentals.
            Use your booking tool to create the booking the user asks for.
            """;

    @Bean
    @Qualifier("chatClientBookingNaive")
    public ChatClient chatClientBookingNaive(ChatClient.Builder chatClientBuilder,
                                             NaiveReservationTool naiveReservationTool,
                                             ToolCallingManager toolCallingManager) {
        return bookingClient(chatClientBuilder, toolCallingManager, naiveReservationTool);
    }

    @Bean
    @Qualifier("chatClientBookingHardened")
    public ChatClient chatClientBookingHardened(ChatClient.Builder chatClientBuilder,
                                                HardenedReservationTool hardenedReservationTool,
                                                ToolCallingManager toolCallingManager) {
        return bookingClient(chatClientBuilder, toolCallingManager, hardenedReservationTool);
    }

    private ChatClient bookingClient(ChatClient.Builder builder, ToolCallingManager toolCallingManager, Object tool) {
        return builder.clone()
                .defaultSystem(BOOKING_SYSTEM_PROMPT)
                .defaultOptions(BedrockChatOptions.builder().internalToolExecutionEnabled(false).build())
                .defaultTools(tool)
                .defaultAdvisors(ToolCallAdvisor.builder().toolCallingManager(toolCallingManager).build())
                .build();
    }
}
