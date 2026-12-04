package com.varshadas.bedrock.controller;

import com.varshadas.bedrock.advisor.TokenCounterAdvisor;
import com.varshadas.bedrock.controller.ToolSearchDemoController.ChatRequest;
import com.varshadas.bedrock.controller.ToolSearchDemoController.ChatResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.*;

/**
 * REST endpoints for the "silent retry loop" demo.
 *
 * <ul>
 *   <li>{@code POST /demo/chat/booking-naive}: vague tool contract and a bare "400 Bad Request" error</li>
 *   <li>{@code POST /demo/chat/booking-hardened}: explicit format contract and an actionable error</li>
 * </ul>
 *
 * <p>Both return the same {@link ChatResponse} shape as the Tool Search demo, so {@code llmCalls},
 * {@code toolsInvoked} and per-round tool calls can be compared with the Jaeger trace.
 */
@RestController
@RequestMapping("/demo/chat")
@CrossOrigin(origins = "*")
public class RetryLoopDemoController {

    private final ChatClient chatClientBookingNaive;
    private final ChatClient chatClientBookingHardened;

    public RetryLoopDemoController(
            @Qualifier("chatClientBookingNaive") ChatClient chatClientBookingNaive,
            @Qualifier("chatClientBookingHardened") ChatClient chatClientBookingHardened) {
        this.chatClientBookingNaive = chatClientBookingNaive;
        this.chatClientBookingHardened = chatClientBookingHardened;
    }

    @PostMapping("/booking-naive")
    public ChatResponse bookingNaive(@RequestBody ChatRequest request) {
        return run("booking-naive", chatClientBookingNaive, request);
    }

    @PostMapping("/booking-hardened")
    public ChatResponse bookingHardened(@RequestBody ChatRequest request) {
        return run("booking-hardened", chatClientBookingHardened, request);
    }

    private ChatResponse run(String approach, ChatClient chatClient, ChatRequest request) {
        var counter = new TokenCounterAdvisor();
        String content = chatClient.prompt()
                .user(request.message())
                .advisors(spec -> spec.advisors(counter))
                .call()
                .content();
        return new ChatResponse(approach, content,
                counter.getTotalPromptTokens(), counter.getTotalCompletionTokens(), counter.getTotalTokens(),
                counter.getLlmCallCount(), counter.getToolsInvoked(), counter.getRounds());
    }
}
