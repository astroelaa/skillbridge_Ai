package com.skillbridge.backend.sandbox;

import java.lang.reflect.RecordComponent;
import java.util.List;

import com.skillbridge.backend.api.ai.MockAiProvider;
import com.skillbridge.backend.api.ai.dto.AiMessageRequest;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * THE MESSAGES OF THE ASSISTANT — the scenarios T-1, T-2, T-3, T-5, T-6,
 * T-10 and T-28, and the two read-only routes.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiMessagesHttpTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";
    private static final String SUSPENDED_TOKEN = "sandbox-token-suspended";
    private static final String UNKNOWN_TOKEN = "sandbox-token-unknown";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockAiProvider provider;

    @BeforeEach
    void forgetTheCapturedPayloads() {
        provider.reset();
    }

    // ── T-1 ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("T-1: a valid token and a valid question are answered")
    void aValidTokenAndAValidQuestionAreAnswered() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").isNotEmpty())
                .andExpect(jsonPath("$.fallbackUsed").value(false))
                .andExpect(jsonPath("$.model").value("sandbox-model"))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(jsonPath("$.sessionId").doesNotExist());

        assertThat(provider.captured()).hasSize(1);
    }

    @Test
    @DisplayName("T-1: the answer carries no e-mail, no uuid of the caller and no session id")
    void theAnswerCarriesNoMemberData() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("active.member@example.invalid")
                .doesNotContain("11111111-1111-1111-1111-111111111111")
                .doesNotContain("sessionId");
    }

    // ── T-2 ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("T-2: no token is answered AI002 and the provider is not called")
    void noTokenIsAnsweredAi002() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AI002"))
                .andExpect(jsonPath("$.error.status").value(401));

        assertThat(provider.captured()).isEmpty();
    }

    @Test
    @DisplayName("T-2: a malformed authorization header is answered AI002 and not with the code of the guard")
    void aMalformedHeaderIsAnsweredAi002() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Token something")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AI002"));

        assertThat(provider.captured()).isEmpty();
    }

    @Test
    @DisplayName("T-2: a token the data double does not know is answered AI002")
    void anUnknownTokenIsAnsweredAi002() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + UNKNOWN_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AI002"));

        assertThat(provider.captured()).isEmpty();
    }

    // ── T-3 ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("T-3: a suspended member is answered AI003, out of the refusal of the database")
    void aSuspendedMemberIsAnsweredAi003() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + SUSPENDED_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?"}"""))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("AI003"))
                .andExpect(jsonPath("$.error.status").value(403));

        assertThat(provider.captured()).isEmpty();
    }

    // ── T-5 and T-6 ────────────────────────────────────────────────────────

    @Test
    @DisplayName("T-5: a blank question is answered AI001")
    void aBlankQuestionIsAnsweredAi001() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"   "}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("AI001"));

        assertThat(provider.captured()).isEmpty();
    }

    @Test
    @DisplayName("T-6: a question of 2001 characters is answered AI001")
    void anOversizedQuestionIsAnsweredAi001() throws Exception {
        String question = "x".repeat(2001);
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + question + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("AI001"));

        assertThat(provider.captured()).isEmpty();
    }

    // ── T-10 ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("T-10: a forged selector is ignored and the unknown key is ignored")
    void aForgedSelectorIsIgnored() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I learning?",
                                 "context":{"skills":{"memberId":"22222222-2222-2222-2222-222222222222"},
                                            "unknownKey":{"whatever":true}}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources").isArray());

        String payload = provider.lastCaptured().payload();
        assertThat(payload)
                .doesNotContain("22222222-2222-2222-2222-222222222222")
                .doesNotContain("memberId")
                .doesNotContain("unknownKey")
                .doesNotContain("whatever");
        // The caller's OWN skills are there: the value was ignored, not the
        // category.
        assertThat(payload).contains("React");
    }

    // ── T-28 ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("T-28: a request that carries a session id is answered, and nothing carries a session id")
    void aRequestWithASessionIdIsAnswered() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I use useEffect?","sessionId":"conversation-42"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("sessionId");
        assertThat(provider.lastCaptured().payload()).doesNotContain("sessionId");
    }

    @Test
    @DisplayName("T-28: the request itself has no session id field at all")
    void theRequestHasNoSessionIdField() {
        List<String> fields = List.of(AiMessageRequest.class.getRecordComponents())
                .stream().map(RecordComponent::getName).toList();
        assertThat(fields).containsExactly("question", "topic", "context");
        assertThat(fields).doesNotContain("sessionId");
    }

    // ── the two read-only routes ───────────────────────────────────────────

    @Test
    @DisplayName("the status carries the state and never the key, the url or member data")
    void theStatusCarriesTheStateAndNothingElse() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/ai/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.model").value("sandbox-model"))
                .andExpect(jsonPath("$.remainingThisHour").isNumber())
                .andExpect(jsonPath("$.fallbackAvailable").value(true))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("api-key")
                .doesNotContain("apiKey")
                .doesNotContain("base-url")
                .doesNotContain("active.member@example.invalid")
                .doesNotContain("sessionId");
    }

    @Test
    @DisplayName("the status without a token is answered AI002")
    void theStatusWithoutATokenIsAnsweredAi002() throws Exception {
        mockMvc.perform(get("/api/ai/status"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AI002"));
    }

    @Test
    @DisplayName("the topics come from the catalogue and are not hard-coded")
    void theTopicsComeFromTheCatalogue() throws Exception {
        mockMvc.perform(get("/api/ai/topics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics").isArray())
                .andExpect(jsonPath("$.topics[0]").value("React"))
                .andExpect(jsonPath("$.topics.length()").value(5));
    }
}
