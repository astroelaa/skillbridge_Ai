package com.skillbridge.backend.api.ai;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.skillbridge.backend.api.ApiFunction;
import com.skillbridge.backend.api.DatabaseFunctionGateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-31: THE PROJECTION IS THE BOUNDARY — and it is proved on its own.
 *
 * <p>This test does not go through HTTP and does not need a Spring context:
 * it hands {@link AiContextBuilder} a gateway that answers with rows full of
 * fields that must never travel, and it checks what comes out.
 *
 * <p><strong>WHY IT IS SEPARATE FROM THE HTTP TEST</strong><br>
 * The HTTP test proves that the payload of a real call is clean. This test
 * proves something stronger and more precise: that the CLEAN comes from the
 * projection, and not from the accident that the fixtures of that day held
 * nothing dangerous. Add {@code email} to the allowlist of the requests and
 * this test fails at once — and it fails even if nobody sends a request
 * through HTTP.
 *
 * <p><strong>THE ROWS ARE HOSTILE ON PURPOSE</strong><br>
 * Every row below carries an e-mail, a name, an identifier of another member,
 * a free text and a ledger row. Only the fields of the allowlist may come
 * out.
 */
class AiContextBuilderProjectionTest {

    private static final String TOKEN = "a-token-that-is-only-a-test";

    /** The fields that may travel, per category. */
    private static final Map<String, Set<String>> ALLOWED_FIELDS = Map.of(
            "skills", Set.of("skillId", "name", "category", "level", "type"),
            "requests", Set.of("skillName", "state", "createdAt"),
            "sessions", Set.of("skillName", "state", "scheduledAt"),
            "wallet", Set.of("creditsBalance"));

    /** A row that carries everything that must not travel. */
    private static final String HOSTILE_REQUEST = """
            {
              "requestId": "req-1",
              "skillName": "Node.js",
              "state": "requested",
              "createdAt": "2026-01-04T09:00:00Z",
              "email": "member@example.invalid",
              "learnerEmail": "member@example.invalid",
              "counterpartyEmail": "other@example.invalid",
              "counterpartyId": "22222222-2222-2222-2222-222222222222",
              "message": "the free text of the request",
              "bio": "a bio that must never travel",
              "ledger": [{"amount": -8, "memo": "a ledger row"}]
            }""";

    private static final String HOSTILE_SKILLS = """
            {
              "skills": [
                {
                  "skillId": "skill-1",
                  "name": "React",
                  "category": "Frontend",
                  "level": "advanced",
                  "type": "offer",
                  "ownerEmail": "member@example.invalid",
                  "ownerName": "The Member",
                  "firstName": "The"
                }
              ]
            }""";

    private static final String HOSTILE_WALLET = """
            {
              "creditsBalance": 42,
              "openingBalance": 50,
              "closingBalance": 42,
              "ownerEmail": "member@example.invalid",
              "transactions": [{"id": "tx-1", "amount": -8, "memo": "a ledger row"}]
            }""";

    @Test
    @DisplayName("T-31: only the fields of the allowlist come out of a hostile row")
    void onlyTheAllowedFieldsComeOut() {
        AiContextBuilder builder = new AiContextBuilder(
                new HostileGateway(), new ObjectMapper(), new AiProviderProperties());

        List<AiProvider.ContextBlock> blocks = builder.build(TOKEN, Map.of(
                "skills", true,
                "requests", true,
                "sessions", true,
                "wallet", true));

        assertThat(blocks).hasSize(4);

        for (AiProvider.ContextBlock block : blocks) {
            Set<String> allowed = ALLOWED_FIELDS.get(block.category());
            assertThat(allowed).as("the category %s is on the allowlist", block.category()).isNotNull();

            JsonNode content = new ObjectMapper().readTree(block.content());
            for (JsonNode row : rowsOf(content)) {
                Set<String> names = new TreeSet<>(row.propertyNames());
                assertThat(names)
                        .as("the %s row travels only the allowed fields", block.category())
                        .isSubsetOf(allowed);
            }
        }
    }

    @Test
    @DisplayName("T-31: the values of the forbidden fields are absent, not only their names")
    void theValuesOfTheForbiddenFieldsAreAbsent() {
        AiContextBuilder builder = new AiContextBuilder(
                new HostileGateway(), new ObjectMapper(), new AiProviderProperties());

        List<AiProvider.ContextBlock> blocks = builder.build(TOKEN, Map.of(
                "skills", true,
                "requests", true,
                "sessions", true,
                "wallet", true));

        String everything = blocks.stream()
                .map(AiProvider.ContextBlock::content)
                .reduce("", (a, b) -> a + " " + b);

        assertThat(everything)
                .doesNotContain("member@example.invalid")
                .doesNotContain("other@example.invalid")
                .doesNotContain("22222222-2222-2222-2222-222222222222")
                .doesNotContain("the free text of the request")
                .doesNotContain("a bio that must never travel")
                .doesNotContain("a ledger row")
                .doesNotContain("The Member")
                .doesNotContain("firstName");
    }

    @Test
    @DisplayName("T-31: the allowed fields do come out — the projection does not empty the context")
    void theAllowedFieldsDoComeOut() {
        AiContextBuilder builder = new AiContextBuilder(
                new HostileGateway(), new ObjectMapper(), new AiProviderProperties());

        List<AiProvider.ContextBlock> blocks = builder.build(TOKEN, Map.of(
                "skills", true,
                "requests", true,
                "wallet", true));

        String everything = blocks.stream()
                .map(AiProvider.ContextBlock::content)
                .reduce("", (a, b) -> a + " " + b);

        assertThat(everything)
                .contains("Node.js")
                .contains("requested")
                .contains("React")
                .contains("creditsBalance")
                .contains("42");
    }

    private static List<JsonNode> rowsOf(JsonNode content) {
        List<JsonNode> rows = new java.util.ArrayList<>();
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

    /**
     * A gateway that answers with hostile rows.
     *
     * <p>It answers the three functions of the context and refuses everything
     * else, exactly as the data double of the sandbox does — but the rows it
     * answers with are full of fields that must never travel.
     */
    private static final class HostileGateway extends DatabaseFunctionGateway {

        private HostileGateway() {
            super(null);
        }

        @Override
        public String callOne(ApiFunction function, Object... values) {
            return switch (function) {
                case GET_MY_SKILLS -> HOSTILE_SKILLS;
                case GET_MY_WALLET -> HOSTILE_WALLET;
                default -> throw new UnsupportedOperationException(function.functionName());
            };
        }

        @Override
        public List<String> callMany(ApiFunction function, Object... values) {
            return switch (function) {
                case LIST_MY_REQUESTS -> List.of(HOSTILE_REQUEST);
                case LIST_MY_SESSIONS -> List.of(HOSTILE_REQUEST);
                default -> throw new UnsupportedOperationException(function.functionName());
            };
        }
    }
}
