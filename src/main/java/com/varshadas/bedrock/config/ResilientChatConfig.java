package com.varshadas.bedrock.config;

import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Two ChatClients for the runtime model failover demo, one per Bedrock model.
 *
 * <p>Model IDs come from {@code app.models.primary} and {@code app.models.secondary}. Both clients are
 * plain chat (no tools, no memory, no RAG) so the trace shows only the failover. Token usage is
 * captured per request by attaching a {@code TokenCounterAdvisor} in {@code ModelOrchestratorService},
 * because that advisor holds per-request counters and must not be shared as a default advisor.
 */
@Configuration
public class ResilientChatConfig {

    private static final String SYSTEM_PROMPT = """
            You are a helpful assistant for Unicorn Rentals. Answer briefly, in 2-3 sentences.
            """;

    @Bean
    @Qualifier("primaryChatClient")
    public ChatClient primaryChatClient(ChatClient.Builder chatClientBuilder,
                                        @Value("${app.models.primary}") String model) {
        return client(chatClientBuilder, model);
    }

    @Bean
    @Qualifier("secondaryChatClient")
    public ChatClient secondaryChatClient(ChatClient.Builder chatClientBuilder,
                                          @Value("${app.models.secondary}") String model) {
        return client(chatClientBuilder, model);
    }

    private ChatClient client(ChatClient.Builder builder, String model) {
        return builder.clone()
                .defaultSystem(SYSTEM_PROMPT)
                .defaultOptions(BedrockChatOptions.builder().model(model).build())
                .build();
    }
}
