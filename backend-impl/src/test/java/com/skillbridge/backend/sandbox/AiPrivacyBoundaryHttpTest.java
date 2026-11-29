package com.skillbridge.backend.sandbox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.skillbridge.backend.api.ai.MockAiProvider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-4 and T-31: THE PRIVACY BOUNDARY — proved, not assumed.
 *
 * <p>The assertion is made on the CAPTURED OUTBOUND REQUEST — the body the
 * mock provider was asked to send — and not on a reading of the code.
 *
 * <p><strong>THE FIXTURE CARRIES THE FORBIDDEN VALUES INSIDE THE SERVED ROWS</strong><br>
 * The e-mail of the member, the display name of the member, the e-mail of
 * the OTHER member and the name of the other member sit inside the skill
 * rows, the request rows, the session rows and the wallet — not only at the
 * top of the caller. The boundary under test is the PROJECTION of a row, so
 * the forbidden fields have to be inside the row that is served: a fixture
 * whose sensitive values sat one level too high would have made the
 * assertions pass for the wrong reason.
 *
 * <p><strong>THE NEGATIVE CONTROL</strong><br>
 * {@link #theFixtureReallyCarriesTheForbiddenValues()} proves that the
 * forbidden values ARE in the rows that are served. Without it, "the payload
 * does not contain them" could pass because the fixture never had them.
 *
 * <p><strong>THE STRUCTURAL ASSERTION</strong><br>
 * The captured context is parsed and every field name is compared with the
 * allowlist of its category. This is stronger than a search for a string: a
 * new column that nobody thought of — {@code email}, {@code bio},
 * {@code counterpartyId} — fails the test by its NAME, even when its value
 * is something nobody guessed.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.ai.model=sandbox-model",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class AiPrivacyBoundaryHttpTest {

    private static final String ACTIVE_TOKEN = "sandbox-token-active";

    /** The fields that may travel, per category — the allowlist of the contract. */
    private static final Map<String, Set<String>> ALLOWED_FIELDS = Map.of(
            "skills", Set.of("skillId", "name", "category", "level", "type"),
            "requests", Set.of("skillName", "state", "createdAt"),
            "sessions", Set.of("skillName", "state", "scheduledAt"),
            "wallet", Set.of("creditsBalance"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockAiProvider provider;

    @Autowired
    private ObjectMapper mapper;

    @BeforeEach
    void forgetTheCapturedPayloads() {
        provider.reset();
    }

    @Test
    @DisplayName("T-31: the negative control — the fixture really carries the forbidden values inside the rows")
    void theFixtureReallyCarriesTheForbiddenValues() throws Exception {
        String fixtures = Files.readString(Paths.get("../fixtures/members.json"));
        JsonNode callers = mapper.readTree(fixtures).path("callers").path(ACTIVE_TOKEN);

        // Inside the SERVED ROWS, not only at the top of the caller.
        assertThat(callers.path("skills").get(0).path("ownerEmail").asString())
                .isEqualTo("active.member@example.invalid");
        assertThat(callers.path("skills").get(0).path("ownerName").asString())
                .isEqualTo("Active Member");
        assertThat(callers.path("requests").get(0).path("learnerEmail").asString())
                .isEqualTo("active.member@example.invalid");
        assertThat(callers.path("requests").get(0).path("counterpartyEmail").asString())
                .isEqualTo("other.member@example.invalid");
        assertThat(callers.path("sessions").get(0).path("counterpartyEmail").asString())
                .isEqualTo("other.member@example.invalid");
        assertThat(callers.path("sessions").get(0).path("counterpartyName").asString())
                .isEqualTo("Other Member");
        assertThat(callers.path("wallet").path("ownerEmail").asString())
                .isEqualTo("active.member@example.invalid");
    }

    @Test
    @DisplayName("T-31: every field of every served row is on the allowlist of its category — by name")
    void everyFieldOfEveryServedRowIsOnTheAllowlist() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?",
                                 "context":{"skills":true,"requests":true,"sessions":true,"wallet":true}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources").isArray())
                .andExpect(jsonPath("$.sources.length()").value(4));

        var captured = provider.lastCaptured();

        for (var block : captured.context()) {
            Set<String> allowed = ALLOWED_FIELDS.get(block.category());
            assertThat(allowed).as("the category %s is on the allowlist", block.category()).isNotNull();

            JsonNode content = mapper.readTree(block.content());
            for (JsonNode row : rowsOf(content)) {
                Set<String> names = new TreeSet<>(row.propertyNames());
                assertThat(names)
                        .as("the %s row travels only the allowed fields", block.category())
                        .isSubsetOf(allowed);
                assertThat(names).as("the %s row is not empty", block.category()).isNotEmpty();
            }
        }
    }

    @Test
    @DisplayName("T-4: the captured outbound payload holds the caller's own rows and nothing else")
    void theCapturedOutboundPayloadHoldsNothingElse() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?",
                                 "context":{"skills":true,"requests":true,"sessions":true,"wallet":true}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources").isArray())
                .andExpect(jsonPath("$.sources.length()").value(4));

        String payload = provider.lastCaptured().payload();

        // What MUST be there: the caller's own rows, reduced to the allowed
        // fields.
        assertThat(payload)
                .contains("React")
                .contains("UI design")
                .contains("Node.js")
                .contains("creditsBalance")
                .contains("42");

        // What must NOT be there: the profile of the caller.
        assertThat(payload)
                .doesNotContain("active.member@example.invalid")
                .doesNotContain("Active Member")
                .doesNotContain("Active")
                .doesNotContain("a bio that must never travel")
                .doesNotContain("Neverland")
                .doesNotContain("gender")
                .doesNotContain("dateOfBirth")
                .doesNotContain("11111111-1111-1111-1111-111111111111");

        // What must NOT be there: the free text of a request and the note of a
        // session.
        assertThat(payload)
                .doesNotContain("the free-text message the learner wrote, which must never travel")
                .doesNotContain("a private note that must never travel");

        // What must NOT be there: the ledger of the wallet.
        assertThat(payload)
                .doesNotContain("a ledger row that must never travel")
                .doesNotContain("tx-1")
                .doesNotContain("openingBalance")
                .doesNotContain("closingBalance")
                .doesNotContain("transactions");

        // What must NOT be there: a dispute.
        assertThat(payload).doesNotContain("dispute");

        // What must NOT be there: the other member — not the identifier, not
        // the profile, not the rows, and not the e-mail that now sits INSIDE
        // the rows of the caller.
        assertThat(payload)
                .doesNotContain("22222222-2222-2222-2222-222222222222")
                .doesNotContain("other.member@example.invalid")
                .doesNotContain("Other Member")
                .doesNotContain("another member's bio, which must never travel")
                .doesNotContain("another member's message, which must never travel")
                .doesNotContain("another member's note, which must never travel")
                .doesNotContain("another member's ledger row");

        // The names of the forbidden columns are absent as well — a column
        // that travels empty would still be a column that travels.
        assertThat(payload)
                .doesNotContain("ownerEmail")
                .doesNotContain("ownerName")
                .doesNotContain("learnerEmail")
                .doesNotContain("counterpartyEmail")
                .doesNotContain("counterpartyName")
                .doesNotContain("counterpartyId")
                .doesNotContain("ownerId")
                .doesNotContain("email");
    }

    @Test
    @DisplayName("T-4: the context carries the terms and never the free text")
    void theContextCarriesTheTermsAndNeverTheFreeText() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?",
                                 "context":{"requests":true,"sessions":true}}"""))
                .andExpect(status().isOk());

        var captured = provider.lastCaptured();
        String requests = captured.context().stream()
                .filter(block -> block.category().equals("requests"))
                .findFirst().orElseThrow().content();
        String sessions = captured.context().stream()
                .filter(block -> block.category().equals("sessions"))
                .findFirst().orElseThrow().content();

        assertThat(requests)
                .contains("skillName")
                .contains("state")
                .contains("createdAt")
                .doesNotContain("message")
                .doesNotContain("counterpartyId")
                .doesNotContain("counterpartyEmail")
                .doesNotContain("counterpartyName")
                .doesNotContain("learnerEmail")
                .doesNotContain("req-active-1");

        assertThat(sessions)
                .contains("skillName")
                .contains("state")
                .contains("scheduledAt")
                .doesNotContain("note")
                .doesNotContain("counterpartyId")
                .doesNotContain("counterpartyEmail")
                .doesNotContain("counterpartyName")
                .doesNotContain("sess-active-1");
    }

    @Test
    @DisplayName("T-4: the profile is not read at all")
    void theProfileIsNotReadAtAll() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?","context":{"skills":true}}"""))
                .andExpect(status().isOk());

        String payload = provider.lastCaptured().payload();
        assertThat(payload).doesNotContain("email").doesNotContain("bio").doesNotContain("country");
    }

    @Test
    @DisplayName("T-31: a category the client names with a value is resolved by the server, not by the client")
    void theClientNeverChoosesWhoseRowsAreRead() throws Exception {
        mockMvc.perform(post("/api/ai/messages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ACTIVE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What am I working on?",
                                 "context":{"skills":{"memberId":"22222222-2222-2222-2222-222222222222"},
                                            "sessions":{"token":"sandbox-token-other"}}}"""))
                .andExpect(status().isOk());

        String payload = provider.lastCaptured().payload();

        // The rows of the OTHER member are absent, although the client named
        // the identifier and the token.
        assertThat(payload)
                .doesNotContain("22222222-2222-2222-2222-222222222222")
                .doesNotContain("other.member@example.invalid")
                .doesNotContain("Other Member")
                .doesNotContain("SQL");

        // And the rows of the CALLER are present: the server resolved them
        // from the token.
        assertThat(payload).contains("React");
    }

    /**
     * The rows of a block: an array of objects, or one object.
     *
     * @param content the content of the block
     * @return the rows, never null
     */
    private static List<JsonNode> rowsOf(JsonNode content) {
        List<JsonNode> rows = new ArrayList<>();
        if (content == null) {
            return rows;
        }
        if (content.isArray()) {
            content.values().forEach(rows::add);
            return rows;
        }
        rows.add(content);
        return rows;
    }
}
