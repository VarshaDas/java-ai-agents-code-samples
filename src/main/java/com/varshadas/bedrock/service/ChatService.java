package com.varshadas.bedrock.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

/**
 * Service layer for chat interactions.
 *
 * <p>Each call streams the response token-by-token. The underlying {@link ChatClient}
 * automatically retrieves relevant context from the Bedrock Knowledge Base (RAG)
 * and includes conversation history (memory) before sending the prompt to the model.
 */
@Service
public class ChatService {
    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Streams a chat response for the given prompt.
     *
     * @param prompt   the user's message
     * @param username used as the conversation ID for memory isolation
     * @return a {@link Flux} of response tokens
     */
    public Flux<String> chat(String prompt, String username) {
        return chatClient.prompt().user(prompt)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, username))
                .stream().content();
    }
}
