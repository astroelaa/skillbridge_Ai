package com.skillbridge.backend.sandbox;

import com.skillbridge.backend.api.ai.MockAiProvider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-7: THE PROVIDER TIMES OUT — the failure is honest, and the mock does not
 * answer in place of the provider.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.ai.mock.outcome=timeout",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiProviderTimeoutHttpTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockAiProvider provider;

    @BeforeEach
    void forgetTheCapturedPayloads() {
        provider.reset();
    }

    @Test
    @DisplayName("T-7: a provider that timed out is answered AI005")
    void aProviderThatTimedOutIsAnsweredAi005() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("AI005"))
                .andExpect(jsonPath("$.error.status").value(502));

        // The provider WAS called — and it did not answer. Nothing was
        // answered in its place.
        assertThat(provider.captured()).hasSize(1);
    }
}
