package com.skillbridge.backend.sandbox;

import java.util.stream.Collectors;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import com.skillbridge.backend.api.ai.MockAiProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-30 and T-33: A FAILURE OF THE REAL PROVIDER IS A FAILURE OF THE REQUEST.
 *
 * <p>The provider here is a LOCAL FAKE on the loopback — an
 * OpenAI-compatible endpoint that answers with an error status and with a
 * body that repeats the key and the address of the deployment. There is no
 * real provider, no real key and no network.
 *
 * <p>What is proved here:
 *
 * <ul>
 *   <li>the failure of the provider is AI005 / 502, and nothing else;</li>
 *   <li>the answer is NOT the scripted answer of the mock: the mock is not
 *       even registered next to the real provider, so there is nothing to
 *       fall back to;</li>
 *   <li>neither the key nor the address of the provider travels in the
 *       response body, and neither travels in a log line — not even the
 *       parts of them that the provider itself echoed back.</li>
 * </ul>
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=real",
        "skillbridge.ai.api-key=a-key-that-is-only-a-test",
        "skillbridge.ai.model=test-model",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiRealProviderFailureTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @DynamicPropertySource
    static void theFakeProvider(DynamicPropertyRegistry registry) {
        registry.add("skillbridge.ai.base-url", FakeProviderServer::baseUrl);
    }

    @Test
    @DisplayName("T-30: the failure of the real provider is AI005, and there is no fallback to the mock")
    void theFailureOfTheRealProviderIsNeverAnsweredFromTheMock() throws Exception {
        assertThat(context.getBeanNamesForType(MockAiProvider.class))
                .as("the mock provider is not registered next to the real one")
                .isEmpty();

        MvcResult result = mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?","context":{"skills":true}}"""))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("AI005"))
                .andReturn();

        String body = result.getResponse().getContentAsString();

        // The scripted answer of the mock is not in the body.
        assertThat(body).doesNotContain("sandbox assistant");
        assertThat(body).doesNotContain("the local double of a provider");
    }

    @Test
    @DisplayName("T-33: the key and the address of the provider travel in neither the body nor the logs")
    void theKeyAndTheAddressTravelNowhere() throws Exception {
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
                                    {"question":"What am I working on?"}"""))
                    .andExpect(status().isBadGateway())
                    .andReturn();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        String body = result.getResponse().getContentAsString();
        String logs = appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .collect(Collectors.joining("\n"));

        // The key is nowhere: not in the body, not in a log line.
        assertThat(body).doesNotContain("a-key-that-is-only-a-test");
        assertThat(logs).doesNotContain("a-key-that-is-only-a-test");

        // The address of the provider is nowhere either.
        assertThat(body).doesNotContain("127.0.0.1");
        assertThat(logs).doesNotContain("127.0.0.1");

        // And the body of the provider — which echoed both of them back — is
        // not carried over either.
        assertThat(body).doesNotContain(FakeProviderServer.body());
        assertThat(logs).doesNotContain(FakeProviderServer.body());

        // The failure itself IS reported: the request is not left hanging.
        assertThat(body).contains("AI005");
    }
}
