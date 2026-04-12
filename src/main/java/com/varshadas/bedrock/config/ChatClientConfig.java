package com.varshadas.bedrock.config;

import com.varshadas.bedrock.tool.BookingTool;
import com.varshadas.bedrock.tool.DateTimeTool;
import com.varshadas.bedrock.tool.PricingCalculatorTool;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.bedrockknowledgebase.BedrockKnowledgeBaseVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockagentruntime.BedrockAgentRuntimeClient;
import software.amazon.awssdk.services.bedrockagentruntime.model.SearchType;

import javax.sql.DataSource;

/**
 * Configuration for the ChatClient with conversation memory and RAG (Retrieval-Augmented Generation).
 *
 * <p>This sets up a single {@link ChatClient} wired with two advisors:
 * <ul>
 *   <li>{@link MessageChatMemoryAdvisor} — persists conversation history in H2 via JDBC</li>
 *   <li>{@link QuestionAnswerAdvisor} — retrieves relevant context from a Bedrock Knowledge Base
 *       before each request, enabling RAG</li>
 * </ul>
 *
 * <p>The Bedrock Knowledge Base is read-only — documents are managed through the
 * Knowledge Base's data source sync process (e.g. S3), not through this application.
 */
@Configuration
public class ChatClientConfig {

    private static final String SYSTEM_PROMPT = """
            You are a helpful AI assistant for Unicorn Rentals, a fictional company that rents unicorns.
            Be friendly, helpful, and concise in your responses.
            Answer questions based on the provided context when available.
            If you don't have information, say I don't know, don't think up.
            """;

    @Bean
    public BedrockAgentRuntimeClient bedrockAgentRuntimeClient() {
        return BedrockAgentRuntimeClient.builder()
                .region(Region.US_EAST_1)
                .build();
    }

    @Bean
    public VectorStore vectorStore(BedrockAgentRuntimeClient client) {
        return BedrockKnowledgeBaseVectorStore.builder(client, "2ATKF0MRXJ")
                .topK(5)
                .similarityThreshold(0.5)
                .searchType(SearchType.SEMANTIC)
                .build();
    }

    @Bean
    public ChatClient chatClient(ChatClient.Builder chatClientBuilder, DataSource dataSource, VectorStore vectorStore, DateTimeTool dateTimeTool, PricingCalculatorTool pricingCalculatorTool, BookingTool bookingTool) {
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
                .defaultTools(dateTimeTool, pricingCalculatorTool, bookingTool)
                .build();
    }
}
