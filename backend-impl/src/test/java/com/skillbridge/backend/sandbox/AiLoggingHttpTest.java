package com.skillbridge.backend.sandbox;

import java.util.stream.Collectors;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-25: NOTHING SENSITIVE IS LOGGED.
 *
 * <p>The log output of a whole call is captured and read. The question, the
 * topic, the assembled context, the answer and the api key must be ABSENT;
 * the request identifier and the outcome must be PRESENT. The log line of
 * the assistant carries the identifier of the request, the outcome, the
 * provider, the model, the latency and the SIZE of things — and nothing else.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.ai.api-key=sandbox-secret-key-never-logged",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiLoggingHttpTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";
    private static final String QUESTION = "How do I use useEffect?";
    private static final String TOPIC = "React hooks and their dependency array";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.skillbridge.backend.api.ai.AiProviderProperties properties;

    @Test
    @DisplayName("T-25: the question, the topic, the context, the answer and the key are absent from the logs")
    void nothingSensitiveIsLogged() throws Exception {
        /*
         * THE NEGATIVE CONTROL OF THE KEY.
         *
         * The key is really bound into the settings of this deployment, so
         * "the key is absent from the logs" is a fact about the logging and
         * not an accident of a key that was never configured. The leak of a
         * key through the adapter is proved separately, in
         * AiRealProviderFailureTest, where a real adapter answers.
         */
        assertThat(properties.getApiKey())
                .as("the key of this deployment is really configured")
                .isEqualTo("sandbox-secret-key-never-logged");

        Logger logger = (Logger) LoggerFactory.getLogger("com.skillbridge.backend.api.ai");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        MvcResult result;
        try {
            result = mockMvc.perform(post("/api/ai/messages")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                        {"question":"How do I use useEffect?",
                                         "topic":"React hooks and their dependency array",
                                         "context":{"skills":true,"requests":true,"sessions":true,"wallet":true}}"""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.requestId").isNotEmpty())
                    .andReturn();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        String logs = appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .collect(Collectors.joining("\n"));

        // Absent: the question, the topic, the assembled context, the answer
        // and the key.
        assertThat(logs)
                .doesNotContain(QUESTION)
                .doesNotContain("useEffect")
                .doesNotContain(TOPIC)
                .doesNotContain("React hooks")
                .doesNotContain("UI design")
                .doesNotContain("creditsBalance")
                .doesNotContain("the local double of a provider")
                .doesNotContain("sandbox-secret-key-never-logged")
                .doesNotContain(ACTIVE_TOKEN);

        // Present: the identifier of the request and the outcome.
        String requestId = requestIdOf(result);
        assertThat(requestId).isNotBlank();
        assertThat(logs).contains(requestId);
        assertThat(logs).contains("outcome=ok");
        assertThat(logs).contains("provider=mock");
    }

    private static String requestIdOf(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        String marker = "\"requestId\":\"";
        int start = body.indexOf(marker);
        if (start < 0) {
            return null;
        }
        int from = start + marker.length();
        int to = body.indexOf('"', from);
        return body.substring(from, to);
    }
}
