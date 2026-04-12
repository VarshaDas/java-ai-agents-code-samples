package com.varshadas.bedrock.controller;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.varshadas.bedrock.service.ChatService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * REST controller for chat interactions.
 *
 * <p>Exposes a single streaming endpoint that supports both general chat
 * and RAG-powered Q&amp;A over documents in the Bedrock Knowledge Base.
 */
@RestController
@CrossOrigin(origins = "*")
public class ChatController {

    private final ChatService chatService;
    private final ChatClient.Builder chatClientBuilder;

    public ChatController(ChatService chatService, ChatClient.Builder chatClientBuilder) {
        this.chatService = chatService;
        this.chatClientBuilder = chatClientBuilder;
    }

    /** Request body for chat invocations. */
    public record InvocationRequest(String prompt) {
    }

    /**
     * Streams a chat response as Server-Sent Events.
     *
     * @param request the user's prompt
     * @param auth    optional Authorization header used as the conversation ID
     * @return SSE stream of response tokens
     */
    @PostMapping(value = "invocations/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> handleStreamingInvocation(
            @RequestBody InvocationRequest request,
            @RequestHeader(value = "Authorization", required = false) String auth) {
        String username = auth != null ? auth : "default";
        return chatService.chat(request.prompt(), username);
    }

    // ── Structured Output Demo: unstructured vs structured contrast ──

    private static final String CITY_PROMPT = "Get 5 big cities with their population and most popular food";

    /** Record used by Spring AI to generate a JSON schema and map the model's response. */
    record City(
            String name,
            Integer population,
            @JsonPropertyDescription("Most popular food")
            String food) {}

    /**
     * Returns city data as free-form text — demonstrates the problem
     * with unstructured LLM output (unpredictable format, hard to parse).
     */
    @GetMapping(value = "/unstructured/cities", produces = MediaType.TEXT_PLAIN_VALUE)
    public String getCitiesUnstructured() {
        return chatClientBuilder.build().prompt()
                .user(CITY_PROMPT + ". Respond in plain text, no markdown.")
                .call()
                .content();
    }

    /**
     * Returns city data as a typed {@code List<City>} — demonstrates Spring AI's
     * structured output via JSON schema injection and entity mapping.
     */
    @GetMapping("/structured/cities")
    public List<City> getCitiesStructured() {
        return chatClientBuilder.build().prompt()
                .user(CITY_PROMPT)
                .call()
                .entity(new ParameterizedTypeReference<>() {});
    }
}
