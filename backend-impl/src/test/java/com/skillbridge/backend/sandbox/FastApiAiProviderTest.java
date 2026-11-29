package com.skillbridge.backend.sandbox;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=fastapi",
        "skillbridge.ai.model=gemini-2.0-flash",
        "skillbridge.ai.service-timeout-ms=500",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class FastApiAiProviderTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    private static HttpServer server;
    private static int port;
    private static final AtomicInteger statusToReturn = new AtomicInteger(200);
    private static final AtomicInteger delayMs = new AtomicInteger(0);
    private static final List<String> capturedBodies = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) throws IOException {
        if (server == null) {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            port = server.getAddress().getPort();
            server.createContext("/api/ai/learning-support", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                capturedBodies.add(body);
                int wait = delayMs.get();
                if (wait > 0) {
                    try {
                        Thread.sleep(wait);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
                int status = statusToReturn.get();
                byte[] resp = switch (status) {
                    case 200 -> """
                            {"explanation":"Hooks let you use state.","nextSteps":["Try useState"],"exercises":["Build a counter"]}
                            """.getBytes(StandardCharsets.UTF_8);
                    case 400 -> "{\"error\":\"INVALID_FIELDS\",\"message\":\"bad\"}".getBytes(StandardCharsets.UTF_8);
                    case 502 -> "{\"error\":\"AI_PROVIDER_ERROR\",\"message\":\"down\"}".getBytes(StandardCharsets.UTF_8);
                    case 503 -> "{\"error\":\"AI_SERVICE_UNAVAILABLE\",\"message\":\"off\"}".getBytes(StandardCharsets.UTF_8);
                    default -> "{\"error\":\"OTHER\",\"message\":\"err\"}".getBytes(StandardCharsets.UTF_8);
                };
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, resp.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(resp);
                }
            });
            server.start();
        }
        registry.add("skillbridge.ai.service-url", () -> "http://127.0.0.1:" + port);
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void reset() {
        statusToReturn.set(200);
        delayMs.set(0);
        capturedBodies.clear();
    }

    @Test
    void returnsMappedAnswerAndCapturesSafeOutboundPayload() throws Exception {
        mvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How does useState work?\",\"topic\":\"React\",\"context\":{\"skills\":true}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallbackUsed").value(false))
                .andExpect(jsonPath("$.model").value("gemini-2.0-flash"))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Hooks let you use state.")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Try useState")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Build a counter")));

        assertThat(capturedBodies).hasSize(1);
        String sent = capturedBodies.get(0);
        assertThat(sent).contains("\"skill\":\"React\"");
        assertThat(sent).contains("\"goal\":\"Learn React fundamentals\"");
        assertThat(sent).contains("\"question\":\"How does useState work?\"");
        assertThat(sent).doesNotContain("@");
        assertThat(sent).doesNotContain(ACTIVE_TOKEN);
    }

    @Test
    void maps400ToAi001() throws Exception {
        statusToReturn.set(400);
        mvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain React\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("AI001"));
    }

    @Test
    void maps502ToAi005() throws Exception {
        statusToReturn.set(502);
        mvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain React\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("AI005"));
    }

    @Test
    void maps503ToAi006() throws Exception {
        statusToReturn.set(503);
        mvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain React\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI006"));
    }

    @Test
    void mapsTimeoutToAi005() throws Exception {
        delayMs.set(900);
        mvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain React\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("AI005"));
    }

    @Test
    void defaultServiceTimeoutExceedsFastApi30sTimeout() {
        assertThat(new com.skillbridge.backend.api.ai.AiProviderProperties().getServiceTimeoutMs())
                .isGreaterThan(30000);
    }
}
