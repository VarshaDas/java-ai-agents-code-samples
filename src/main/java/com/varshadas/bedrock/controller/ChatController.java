package com.varshadas.bedrock.controller;

import com.varshadas.bedrock.service.ChatService;
//import org.springframework.ai.document.Document;
//import org.springframework.ai.vectorstore.SearchRequest;
//import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

//import java.util.List;
//import java.util.Map;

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
//    private final VectorStore vectorStore;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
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

//    /** Debug endpoint — test vector store retrieval directly. */
//    @GetMapping("/rag/test")
//    public List<Map<String, Object>> testRag(@RequestParam String query) {
//        List<Document> results = vectorStore.similaritySearch(
//                SearchRequest.builder().query(query).topK(5).build());
//        return results.stream().map(doc -> Map.<String, Object>of(
//                "content", doc.getText(),
//                "score", doc.getScore() != null ? doc.getScore() : 0,
//                "metadata", doc.getMetadata()
//        )).toList();
//    }
}
