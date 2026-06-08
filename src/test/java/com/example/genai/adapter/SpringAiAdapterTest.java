package com.example.genai.adapter;

import com.example.genai.model.Message;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@EnableWireMock({
    @ConfigureWireMock(
        name = "openai",
        baseUrlProperties = "spring.ai.openai.base-url",
        filesUnderClasspath = "wiremock"
    )
})
class SpringAiAdapterTest {

    @Autowired
    private SpringAiAdapter adapter;

    @Test
    void chat_returnsAiContent_whenStubResponds() {
        String response = adapter.chat("Hello", List.of());
        assertThat(response).isNotBlank();
    }

    @Test
    void chat_includesHistoryMessages() {
        List<Message> history = List.of(
                Message.user("What is Java?"),
                Message.ai("Java is a programming language.")
        );
        String response = adapter.chat("Tell me more", history);
        assertThat(response).isNotBlank();
    }

    @Test
    void isHealthy_returnsTrueWhenStubReachable() {
        boolean healthy = adapter.isHealthy();
        assertThat(healthy).isTrue();
    }
}
