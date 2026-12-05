package com.varshadas.bedrock.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.bedrockknowledgebase.BedrockKnowledgeBaseVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockagentruntime.BedrockAgentRuntimeClient;
import software.amazon.awssdk.services.bedrockagentruntime.model.SearchType;

import javax.sql.DataSource;

/**
 * Configuration for the ChatClient with conversation memory, RAG, and tools (local or MCP, see {@link UnicornToolsConfig}).
 */
@Configuration
public class ChatClientConfig {

    private static final String SYSTEM_PROMPT = """
            You are a helpful AI assistant for Unicorn Rentals, a fictional company that rents unicorns.
            Be friendly, helpful, and concise in your responses.
            Answer questions based on the provided context when available.
            If you don't have information, say I don't know, don't think up.
            
            When a user selects a location on the map, use the checkAvailability tool to look up
            unicorn availability at those coordinates. Present the results in a friendly way,
            including available packages, estimated arrival time, and suggest next steps like booking.
            """;

    @Bean
    public BedrockAgentRuntimeClient bedrockAgentRuntimeClient() {
        return BedrockAgentRuntimeClient.builder()
                .region(Region.US_EAST_1)
                .build();
    }

    @Bean
    public VectorStore vectorStore(BedrockAgentRuntimeClient client,
                                   @Value("${app.rag.knowledge-base-id}") String knowledgeBaseId) {
        return BedrockKnowledgeBaseVectorStore.builder(client, knowledgeBaseId)
                .topK(5)
                .similarityThreshold(0.5)
                .searchType(SearchType.SEMANTIC)
                .build();
    }

    @Bean
    public ChatClient chatClient(ChatClient.Builder chatClientBuilder, DataSource dataSource, VectorStore vectorStore, ToolCallbackProvider unicornTools) {
        var chatMemoryRepository = JdbcChatMemoryRepository.builder()
                .dataSource(dataSource)
                .build();

        var chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(20)
                .build();

        return chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        QuestionAnswerAdvisor.builder(vectorStore).build()
                )
                .defaultToolCallbacks(unicornTools)
                .build();
    }
}
