package com.skillbridge.backend.sandbox;

import java.util.List;
import java.util.Set;

import com.skillbridge.backend.api.ApiFunction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-24 and T-32: THE FORBIDDEN FUNCTIONS ARE NEVER CALLABLE — and the
 * allowlist is checked with a DETECTOR, not with the absence of a failure.
 *
 * <p>The first half of this class asks the data double directly: every
 * function of the enum that is not one of the four of the AI context
 * REFUSES. A refusal is a hard failure and not an empty answer, so a
 * violation of the allowlist must be a failing test and never a silent
 * success.
 *
 * <p>The second half is the stronger half. The data double RECORDS every
 * function it was asked for — the refused ones included — and the test then
 * says exactly which functions the assistant called during a full request
 * with all four categories. "Nothing blew up" is not a proof; "these four
 * functions were called and no other one" is.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiForbiddenFunctionsTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    /** The four functions of the AI context — and of nothing else. */
    private static final Set<ApiFunction> ALLOWED = Set.of(
            ApiFunction.GET_MY_SKILLS,
            ApiFunction.LIST_MY_REQUESTS,
            ApiFunction.LIST_MY_SESSIONS,
            ApiFunction.GET_MY_WALLET);

    @Autowired
    private SandboxDatabaseFunctionGateway gateway;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void forgetTheRecordedCalls() {
        gateway.resetCalls();
    }

    @Test
    @DisplayName("T-24: every tier-3 function refuses")
    void everyForbiddenFunctionRefuses() {
        List<ApiFunction> forbidden = List.of(
                ApiFunction.LIST_MY_TRANSACTIONS,
                ApiFunction.LIST_MY_DISPUTES,
                ApiFunction.LIST_EXCHANGE_TURNS,
                ApiFunction.GET_MY_PROFILE,
                ApiFunction.ADMIN_LIST_USERS,
                ApiFunction.ADMIN_LIST_DISPUTES,
                ApiFunction.ADMIN_RESOLVE_DISPUTE,
                ApiFunction.ADMIN_SET_USER_ROLE,
                ApiFunction.ADMIN_SET_USER_STATUS,
                ApiFunction.ADMIN_STATS,
                ApiFunction.LIST_PUBLIC_REVIEWS);

        for (ApiFunction function : forbidden) {
            assertThatThrownBy(() -> gateway.callOne(function, ACTIVE_TOKEN))
                    .as("the function " + function.functionName() + " must refuse")
                    .isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(() -> gateway.callMany(function, ACTIVE_TOKEN))
                    .as("the function " + function.functionName() + " must refuse")
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Test
    @DisplayName("T-24: every function of the enum outside the allowlist refuses")
    void everyFunctionOutsideTheAllowlistRefuses() {
        for (ApiFunction function : ApiFunction.values()) {
            if (ALLOWED.contains(function)) {
                continue;
            }
            assertThatThrownBy(() -> gateway.callOne(function, ACTIVE_TOKEN))
                    .as("the function " + function.functionName() + " must refuse")
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Test
    @DisplayName("T-24: the four functions of the allowlist are answered")
    void theFourFunctionsOfTheAllowlistAreAnswered() {
        assertThat(gateway.callOne(ApiFunction.GET_MY_SKILLS, ACTIVE_TOKEN)).contains("React");
        assertThat(gateway.callMany(ApiFunction.LIST_MY_REQUESTS, ACTIVE_TOKEN, null)).isNotEmpty();
        assertThat(gateway.callMany(ApiFunction.LIST_MY_SESSIONS, ACTIVE_TOKEN, null)).isNotEmpty();
        assertThat(gateway.callOne(ApiFunction.GET_MY_WALLET, ACTIVE_TOKEN)).contains("creditsBalance");
    }

    @Test
    @DisplayName("T-32: a forbidden call is recorded as well as refused")
    void aForbiddenCallIsRecordedAsWellAsRefused() {
        assertThatThrownBy(() -> gateway.callOne(ApiFunction.GET_MY_PROFILE, ACTIVE_TOKEN))
                .isInstanceOf(UnsupportedOperationException.class);

        assertThat(gateway.called())
                .as("the detector saw the forbidden call")
                .contains(ApiFunction.GET_MY_PROFILE);
    }

    @Test
    @DisplayName("T-32: a full request calls the four functions of the allowlist and no other one")
    void aFullRequestCallsOnlyTheFourAllowedFunctions() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?",
                                 "context":{"skills":true,"requests":true,"sessions":true,"wallet":true}}"""))
                .andExpect(status().isOk());

        Set<ApiFunction> called = gateway.calledDistinct();

        assertThat(called)
                .as("the assistant called exactly the four functions of the allowlist")
                .isSubsetOf(ALLOWED)
                .containsAll(ALLOWED);

        // And the ones that must never be called were never called.
        assertThat(called)
                .doesNotContain(ApiFunction.GET_MY_PROFILE)
                .doesNotContain(ApiFunction.LIST_MY_TRANSACTIONS)
                .doesNotContain(ApiFunction.LIST_MY_DISPUTES)
                .doesNotContain(ApiFunction.LIST_EXCHANGE_TURNS)
                .doesNotContain(ApiFunction.LIST_PUBLIC_REVIEWS)
                .doesNotContain(ApiFunction.ADMIN_LIST_USERS)
                .doesNotContain(ApiFunction.ADMIN_LIST_DISPUTES)
                .doesNotContain(ApiFunction.ADMIN_RESOLVE_DISPUTE)
                .doesNotContain(ApiFunction.ADMIN_SET_USER_ROLE)
                .doesNotContain(ApiFunction.ADMIN_SET_USER_STATUS)
                .doesNotContain(ApiFunction.ADMIN_STATS);
    }

    @Test
    @DisplayName("T-32: a request without context still resolves the caller, and nothing else")
    void aRequestWithoutContextCallsOnlyTheCallerResolution() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?"}"""))
                .andExpect(status().isOk());

        assertThat(gateway.calledDistinct())
                .as("only the resolution of the caller was read")
                .containsExactly(ApiFunction.GET_MY_SKILLS);
    }
}
