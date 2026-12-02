package com.skillbridge.backend.sandbox;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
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
import org.springframework.test.web.servlet.MvcResult;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=fastapi",
        "skillbridge.ai.model=gemini-2.0-flash",
        "skillbridge.ai.internal-key=test-internal-key",
        "skillbridge.ai.service-timeout-ms=500",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class FastApiAiProviderTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";
    private static final String INTERNAL_KEY = "test-internal-key";

    private static HttpServer server;
    private static int port;
    private static final AtomicInteger statusToReturn = new AtomicInteger(200);
    private static final AtomicInteger delayMs = new AtomicInteger(0);
    private static final List<String> capturedBodies = new CopyOnWriteArrayList<>();
    private static final List<String> capturedInternalKeys = new CopyOnWriteArrayList<>();
    private static final List<String> capturedRequestIds = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) throws IOException {
        if (server == null) {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            port = server.getAddress().getPort();
            server.createContext("/api/ai/learning-support", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                capturedBodies.add(body);
                capturedInternalKeys.add(exchange.getRequestHeaders().getFirst("X-SkillBridge-AI-Key"));
                capturedRequestIds.add(exchange.getRequestHeaders().getFirst("X-Request-Id"));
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
                            {"explanation":"Hooks let you use state.","workedExample":"A counter uses useState(0).","commonMistakes":["Mutating state directly."],"nextSteps":["Try useState"],"exercises":["Build a counter"],"checkForUnderstanding":"What triggers a render?"}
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

    @Autowired
    private com.skillbridge.backend.api.ai.AiProviderProperties properties;

    @BeforeEach
    void reset() {
        statusToReturn.set(200);
        delayMs.set(0);
        capturedBodies.clear();
        capturedInternalKeys.clear();
        capturedRequestIds.clear();
    }

    @Test
    void sendsInternalKeyAndRequestIdWithoutLoggingTheKey() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger("com.skillbridge.backend.api.ai");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        MvcResult result;
        try {
            result = mvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How does useState work?\",\"topic\":\"React\",\"context\":{\"skills\":true}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallbackUsed").value(false))
                .andExpect(jsonPath("$.model").value("gemini-2.0-flash"))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Hooks let you use state.")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Worked example:")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Common mistakes:")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Try useState")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Build a counter")))
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("Check your understanding:")))
                .andReturn();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        assertThat(capturedBodies).hasSize(1);
        assertThat(capturedInternalKeys).containsExactly(INTERNAL_KEY);
        assertThat(capturedRequestIds).hasSize(1);
        String requestId = capturedRequestIds.get(0);
        assertThat(UUID.fromString(requestId)).isNotNull();
        assertThat(result.getResponse().getContentAsString()).contains("\"requestId\":\"" + requestId + "\"");

        String logs = appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .collect(java.util.stream.Collectors.joining("\n"));
        assertThat(logs).contains(requestId);
        assertThat(logs).doesNotContain(INTERNAL_KEY);

        String sent = capturedBodies.get(0);
        assertThat(sent).contains("\"skill\":\"React\"");
        assertThat(sent).contains("\"goal\":\"Learn React at the advanced level with a worked example and suitable practice.\"");
        assertThat(sent).contains("\"question\":\"How does useState work?\"");
        assertThat(sent)
                .contains("\"context\":[")
                .contains("\"category\":\"skills\"")
                .contains("skill-react");
        assertThat(sent).doesNotContain("@");
        assertThat(sent).doesNotContain(ACTIVE_TOKEN);
    }

    @Test
    void missingSpringInternalKeyMapsToAi006WithoutCallingFastApi() throws Exception {
        String configuredKey = properties.getInternalKey();
        properties.setInternalKey("");
        try {
            mvc.perform(post("/api/ai/messages")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"question\":\"Explain React\"}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.error.code").value("AI006"));
        } finally {
            properties.setInternalKey(configuredKey);
        }
        assertThat(capturedBodies).isEmpty();
        assertThat(capturedInternalKeys).isEmpty();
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
    void defaultServiceTimeoutExceedsFastApi60sTimeout() {
        assertThat(new com.skillbridge.backend.api.ai.AiProviderProperties().getServiceTimeoutMs())
                .isGreaterThan(60000);
    }
}
