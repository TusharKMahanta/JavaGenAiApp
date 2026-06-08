package com.example.genai.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String sessionId = resolveSessionId(request);
        Bucket bucket = buckets.computeIfAbsent(sessionId, this::newBucket);

        if (bucket.tryConsume(1)) {
            return true;
        }

        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"status\":429,\"title\":\"Too Many Requests\",\"detail\":\"Rate limit exceeded. Retry after 60 seconds.\"}");
        return false;
    }

    private String resolveSessionId(HttpServletRequest request) {
        String sessionId = request.getParameter("sessionId");
        if (sessionId != null && !sessionId.isBlank()) {
            return sessionId;
        }
        String ip = request.getRemoteAddr();
        return ip != null ? ip : "unknown";
    }

    private Bucket newBucket(String key) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(10)
                        .refillIntervally(10, Duration.ofMinutes(1))
                        .build())
                .build();
    }
}
