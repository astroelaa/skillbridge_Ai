package com.skillbridge.backend.sandbox;

import com.skillbridge.backend.api.ai.MockAiProvider;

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
 * T-9: THE ASSISTANT IS DISABLED IN THIS DEPLOYMENT — nobody is answered, and
 * the provider is not called.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=false",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.ai.quota-per-hour=1",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiDisabledHttpTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockAiProvider provider;

    @Autowired
    private com.skillbridge.backend.api.ai.AiQuotaService quota;

    @Test
    @DisplayName("T-9: a disabled assistant is answered AI006")
    void aDisabledAssistantIsAnsweredAi006() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI006"))
                .andExpect(jsonPath("$.error.status").value(503));

        assertThat(provider.captured()).isEmpty();
        assertThat(quota.remaining(ACTIVE_TOKEN)).isEqualTo(1);
    }
}
