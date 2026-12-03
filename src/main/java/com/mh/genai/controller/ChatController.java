package com.mh.genai.controller;

import com.mh.genai.model.ChatEvent;
import com.mh.genai.model.ChatHistoryResponse;
import com.mh.genai.model.ChatRequest;
import com.mh.genai.model.ChatResponse;
import com.mh.genai.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/message")
    public ChatResponse sendMessage(@Valid @RequestBody ChatRequest request) {
        return chatService.sendMessage(request);
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @RequestParam String sessionId,
            @RequestParam String message) {
        /*

         Breakdown of the Code
         1. SseEmitter. A class in Spring Web (org.springframework.web.servlet.mvc.method.annotation.
            SseEmitter) used to implement Server-Sent Events (SSE), which allows a server to push asynchronous updates to a client over a single, long-lived HTTP connection.
         2. 60_000L. Sets the connection timeout in milliseconds (60,000 ms = 60 seconds).
            The underscore (_) is a Java feature used simply to make large numbers easier to read, and the L denotes a long data type.

         What Happens in Practice

         1. Connection stays open. When a controller returns this emitter,
            Spring keeps the HTTP connection open instead of closing it immediately after a single response.
         2. Data streaming. Your backend can call emitter.send(...)
            multiple times to push events (like live notifications, stock prices, or progress bars) to the client as they happen.
         3. Timeout behavior. If the connection stays open for 60 seconds without emitter.complete() being called,
            it times out and triggers an AsyncRequestTimeoutException (unless handled via emitter.onTimeout(...)). (Note: Passing 0L disables the timeout, while calling new SseEmitter() without arguments uses the server's default async timeout.)

         */
        SseEmitter emitter = new SseEmitter(60_000L);

        executor.submit(() -> {
            try {
                chatService.streamMessage(sessionId, message)
                        .doOnNext(event -> {
                            try {
                                if (event instanceof ChatEvent.Token(String text)) {
                                    emitter.send(SseEmitter.event().name("token").data(text));
                                } else if (event instanceof ChatEvent.Sources sources) {
                                    emitter.send(SseEmitter.event().name("sources")
                                            .data(sources.sources(), MediaType.APPLICATION_JSON));
                                }
                            } catch (IOException e) {
                                emitter.completeWithError(e);
                            }
                        })
                        .doOnComplete(() -> {
                            try {
                                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                                emitter.complete();
                            } catch (IOException e) {
                                emitter.completeWithError(e);
                            }
                        })
                        .doOnError(emitter::completeWithError)
                        .subscribe();
            } catch (Exception e) {
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    @GetMapping("/history/{sessionId}")
    public ChatHistoryResponse getHistory(@PathVariable String sessionId) {
        return chatService.getHistory(sessionId);
    }

    @DeleteMapping("/session/{sessionId}")
    public ResponseEntity<Void> resetSession(@PathVariable String sessionId) {
        chatService.resetSession(sessionId);
        return ResponseEntity.noContent().build();
    }
}
