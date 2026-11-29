package com.skillbridge.backend.sandbox;

import com.skillbridge.backend.api.ai.AiModerationHook;
import com.skillbridge.backend.api.ai.MockAiProvider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-11: THE PROVIDER REFUSES — the refusal is an honest failure, and the
 * moderation seam is consulted.
 *
 * <p>The hook is replaced here by a mock so that the test can SEE that it was
 * consulted. The real hook of the project is the no-op, and the no-op does
 * nothing at all — that is written down in its own Javadoc, and it is not
 * hidden here either.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.ai.mock.outcome=refusal",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiProviderRefusalHttpTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockAiProvider provider;

    @MockitoBean
    private AiModerationHook moderation;

    @BeforeEach
    void theHookAcceptsEverything() {
        provider.reset();
        when(moderation.review(any(AiModerationHook.Kind.class), anyString()))
                .thenReturn(AiModerationHook.Decision.ACCEPTED);
    }

    @Test
    @DisplayName("T-11: a refusal of the provider is answered AI005")
    void aRefusalIsAnsweredAi005() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("AI005"));

        assertThat(provider.captured()).hasSize(1);
    }

    @Test
    @DisplayName("T-11: the moderation hook is consulted, and the no-op decision cannot resurrect the refusal")
    void theModerationHookIsConsulted() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isBadGateway());

        ArgumentCaptor<AiModerationHook.Kind> kind = ArgumentCaptor.forClass(AiModerationHook.Kind.class);
        verify(moderation, atLeastOnce()).review(kind.capture(), anyString());
        assertThat(kind.getAllValues()).contains(AiModerationHook.Kind.PROVIDER_REFUSAL);
    }
}
