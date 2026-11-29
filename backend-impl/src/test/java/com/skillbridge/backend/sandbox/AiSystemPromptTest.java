package com.skillbridge.backend.sandbox;

import com.skillbridge.backend.api.ai.AiSystemPrompt;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * THE SYSTEM PROMPT — the constant of the repository, and the one that is
 * really sent (owner default OD-8).
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiSystemPromptTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockAiProvider provider;

    @BeforeEach
    void forgetTheCapturedPayloads() {
        provider.reset();
    }

    @Test
    @DisplayName("the prompt is a constant of the repository and it is not empty")
    void thePromptIsAConstantOfTheRepository() {
        assertThat(AiSystemPrompt.TEXT).isNotBlank();
        assertThat(AiSystemPrompt.TEXT).contains("SkillBridge");
    }

    @Test
    @DisplayName("the prompt carries no member data and no secret")
    void thePromptCarriesNoMemberDataAndNoSecret() {
        assertThat(AiSystemPrompt.TEXT)
                .doesNotContain("@")
                .doesNotContain("sandbox-token")
                .doesNotContain("api-key")
                .doesNotContain("apiKey");
    }

    @Test
    @DisplayName("the prompt that is sent is the constant of the repository")
    void thePromptThatIsSentIsTheConstant() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer sandbox-token-active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isOk());

        assertThat(provider.lastCaptured().systemPrompt()).isEqualTo(AiSystemPrompt.TEXT);
    }
}
