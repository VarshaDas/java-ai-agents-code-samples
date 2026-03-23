package com.varshadas.bedrock.service;

import org.springaicommunity.agentcore.annotation.AgentCoreInvocation;
import org.springaicommunity.agentcore.context.AgentCoreContext;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

/**
 * AgentCore invocation handler — the entry point when deployed on Amazon Bedrock AgentCore.
 *
 * <p>This replaces {@link com.varshadas.bedrock.controller.ChatController} in the AgentCore
 * deployment. AgentCore calls this method for every invocation.
 *
 * <p>Uses the Authorization header as session ID if present, otherwise falls back to "default".
 */
@Service
public class InvocationService {

    private final ChatService chatService;

    public InvocationService(ChatService chatService) {
        this.chatService = chatService;
    }

    /** Request body for AgentCore invocations. */
    public record InvocationRequest(String prompt) {
    }

    /**
     * Handles an AgentCore invocation request.
     *
     * @param request the user's prompt
     * @param context AgentCore context containing headers
     * @return SSE stream of response tokens
     */
    @AgentCoreInvocation
    public Flux<String> handleInvocation(InvocationRequest request, AgentCoreContext context) {
        String sessionId = context.getHeader("X-Session-Id");
        if (sessionId == null || sessionId.isBlank()) {
            sessionId = "default";
        }
        return chatService.chat(request.prompt(), sessionId);
    }
}
