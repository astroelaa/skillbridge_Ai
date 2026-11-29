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
 * T-8: THE QUOTA IS EXHAUSTED — the refusal happens BEFORE the provider is
 * called, so an exhausted quota costs nothing.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.ai.quota-per-hour=1",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiQuotaHttpTest {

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
    @DisplayName("T-8: the call after the quota is used up is answered AI004 and the provider is not called")
    void theCallAfterTheQuotaIsUsedUpIsAnsweredAi004() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"And useMemo?"}"""))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("AI004"))
                .andExpect(jsonPath("$.error.status").value(429));

        // The provider was called once, for the first question only.
        assertThat(provider.captured()).hasSize(1);
    }
}
