package com.skillbridge.backend.api.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.skillbridge.backend.api.ApiFunction;
import com.skillbridge.backend.api.DatabaseFunctionGateway;
import com.skillbridge.backend.api.ai.AiProvider.ContextBlock;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * THE CONTEXT — the caller's own rows, and only the caller's own rows.
 *
 * <p><strong>THE DOOR IS THE SHARED GATEWAY</strong><br>
 * Every row of the context comes from the concrete
 * {@link DatabaseFunctionGateway}, with the shared {@link ApiFunction} enum.
 * The name of the function is a compile-time constant of that enum, so there
 * is no path in this class in which a client chooses a function, and no path
 * in which a client chooses whose rows are read: the token is the only
 * argument, and the database resolves the caller from it.
 *
 * <p><strong>ONLY THE ALLOWED FUNCTIONS</strong><br>
 * Four tier-1 functions, and only those four: the skills, the requests, the
 * sessions and the wallet of the caller. The ledger, the disputes, the
 * exchange turns, the profile and every administrative function are not
 * called, so they cannot be called by accident — and {@code GET_MY_PROFILE}
 * does not appear anywhere in this class, because the owner removed the
 * profile from the AI context in v1.
 *
 * <p><strong>ONLY THE ALLOWED FIELDS</strong><br>
 * Every row is reduced to a fixed list of fields before it leaves this class.
 * The reduction is a projection, not a filter of what may be read: a field
 * that is not on the list is never copied, so the free text of a request, the
 * note of a session, the ledger of the wallet and the identifier of the other
 * party are not in the object that travels — they were never in it.
 *
 * <p><strong>ONLY WHAT THE MEMBER ASKED FOR</strong><br>
 * A category is read when the request names it. The VALUE the client put
 * inside a category is ignored entirely, so a forged member identifier never
 * reaches the provider, and an unknown key is ignored as well.
 */
@Component
public class AiContextBuilder {

    /** The skills of the caller: the catalogue id may travel, it is public data. */
    private static final List<String> SKILL_FIELDS = List.of("skillId", "name", "category", "level", "type");

    /** The requests of the caller: the terms only, never the free text. */
    private static final List<String> REQUEST_FIELDS = List.of("skillName", "state", "createdAt");

    /** The sessions of the caller: the terms only, never the other party. */
    private static final List<String> SESSION_FIELDS = List.of("skillName", "state", "scheduledAt");

    /** The wallet of the caller: a number, never the ledger. */
    private static final List<String> WALLET_FIELDS = List.of("creditsBalance");

    /** The categories, in the order they are read and in the order they travel. */
    private static final List<String> CATEGORIES = List.of("skills", "requests", "sessions", "wallet");

    private final DatabaseFunctionGateway gateway;
    private final ObjectMapper mapper;
    private final AiProviderProperties properties;

    /**
     * @param gateway    the one door to the business logic
     * @param mapper     the JSON reader of the project
     * @param properties the limits of the assistant
     */
    public AiContextBuilder(DatabaseFunctionGateway gateway, ObjectMapper mapper, AiProviderProperties properties) {
        this.gateway = gateway;
        this.mapper = mapper;
        this.properties = properties;
    }

    /**
     * PROVES THAT THE CALLER EXISTS AND THAT THE ACCOUNT IS ACTIVE.
     *
     * <p>The rule itself stays in the database: the function refuses a
     * suspended account and refuses a token it cannot resolve, and this class
     * lets that refusal travel up untouched. Nothing is re-derived here, and
     * the rows that are read to make the call are discarded: this step is
     * about the account, not about the context.
     *
     * <p>The call is made even when the member asked for no context at all,
     * because the assistant must know WHO is asking before it answers. When
     * the member did ask for the skills, the same function is read a second
     * time by {@link #build(String, Map)}; the cost of that second call is one
     * query of the caller's own rows, and it buys a context builder that
     * never has to remember anything between two calls.
     *
     * @param token the bearer token of the caller
     */
    public void resolveCaller(String token) {
        gateway.callOne(ApiFunction.GET_MY_SKILLS, token);
    }

    /**
     * BUILDS THE CONTEXT — the categories the member asked for, reduced to the
     * allowed fields.
     *
     * @param token     the bearer token of the caller
     * @param requested the categories the member named; unknown keys and every
     *                  value inside a key are ignored
     * @return one block per category that was read; empty when the member
     *         asked for no context
     */
    public List<ContextBlock> build(String token, Map<String, Object> requested) {
        if (requested == null || requested.isEmpty()) {
            return List.of();
        }

        Budget budget = new Budget(properties.getMaxContextMessages(), properties.getMaxContextChars());
        List<ContextBlock> blocks = new ArrayList<>();

        for (String category : CATEGORIES) {
            if (!requested.containsKey(category)) {
                continue;
            }
            switch (category) {
                case "skills" -> blocks.add(skills(token, budget));
                case "requests" -> blocks.add(rows(token, ApiFunction.LIST_MY_REQUESTS, REQUEST_FIELDS, budget));
                case "sessions" -> blocks.add(rows(token, ApiFunction.LIST_MY_SESSIONS, SESSION_FIELDS, budget));
                case "wallet" -> blocks.add(wallet(token, budget));
                default -> {
                    // There is no other category. The list above is the whole
                    // allowlist, and the default branch exists only so that a
                    // category added to the list without a case here fails
                    // loudly instead of quietly sending nothing.
                    throw new IllegalStateException("the context category " + category + " has no rule");
                }
            }
        }
        return blocks;
    }

    private ContextBlock skills(String token, Budget budget) {
        String document = gateway.callOne(ApiFunction.GET_MY_SKILLS, token);
        JsonNode root = read(document);
        List<Map<String, Object>> projected = project(root == null ? null : root.get("skills"), SKILL_FIELDS);
        return array("skills", projected, budget);
    }

    private ContextBlock rows(String token, ApiFunction function, List<String> fields, Budget budget) {
        List<String> documents = gateway.callMany(function, token, null);
        List<Map<String, Object>> projected = new ArrayList<>();
        if (documents != null) {
            for (String document : documents) {
                // Every document of a set is ONE row of the caller.
                Map<String, Object> row = projectRow(read(document), fields);
                if (!row.isEmpty()) {
                    projected.add(row);
                }
            }
        }
        String category = function == ApiFunction.LIST_MY_REQUESTS ? "requests" : "sessions";
        return array(category, projected, budget);
    }

    private ContextBlock wallet(String token, Budget budget) {
        String document = gateway.callOne(ApiFunction.GET_MY_WALLET, token);
        JsonNode root = read(document);
        Map<String, Object> projected = projectRow(root, WALLET_FIELDS);
        String content = projected.isEmpty() ? "{}" : mapper.writeValueAsString(projected);
        if (content.length() > budget.characters) {
            content = content.substring(0, Math.max(0, budget.characters));
        }
        budget.characters -= content.length();
        return new ContextBlock("wallet", content);
    }

    /**
     * The rows of one category, as a JSON array, within the limits.
     */
    private ContextBlock array(String category, List<Map<String, Object>> projected, Budget budget) {
        StringBuilder content = new StringBuilder("[");
        int rows = 0;
        int characters = 1;
        for (Map<String, Object> row : projected) {
            if (rows >= budget.rows) {
                break;
            }
            String text = mapper.writeValueAsString(row);
            if (characters + text.length() + 1 > budget.characters) {
                break;
            }
            if (rows > 0) {
                content.append(',');
                characters++;
            }
            content.append(text);
            characters += text.length();
            rows++;
        }
        content.append(']');
        budget.rows -= rows;
        budget.characters -= characters;
        return new ContextBlock(category, content.toString());
    }

    /**
     * WHAT IS LEFT OF THE CONTEXT BUDGET — the rows and the characters that
     * the categories may still use.
     */
    private static final class Budget {
        private int rows;
        private int characters;

        private Budget(int rows, int characters) {
            this.rows = rows;
            this.characters = characters;
        }
    }

    /**
     * THE PROJECTION — the rows, reduced to the fields that may travel.
     *
     * <p>A field that is not on the list is not copied. That is the whole
     * privacy boundary of this class, and it is a projection rather than a
     * filter of what may be read: what is not on the list was never put into
     * the map.
     *
     * @param rows   the rows as the database wrote them
     * @param fields the fields that may travel
     * @return the rows, reduced
     */
    private List<Map<String, Object>> project(JsonNode rows, List<String> fields) {
        List<Map<String, Object>> projected = new ArrayList<>();
        if (rows == null || !rows.isArray()) {
            return projected;
        }
        for (JsonNode row : rows) {
            Map<String, Object> reduced = projectRow(row, fields);
            if (!reduced.isEmpty()) {
                projected.add(reduced);
            }
        }
        return projected;
    }

    /**
     * ONE ROW, reduced to the fields that may travel.
     *
     * @param row    the row as the database wrote it
     * @param fields the fields that may travel
     * @return the row, reduced; empty when the row is not an object
     */
    private Map<String, Object> projectRow(JsonNode row, List<String> fields) {
        Map<String, Object> reduced = new LinkedHashMap<>();
        if (row == null || !row.isObject()) {
            return reduced;
        }
        for (String field : fields) {
            JsonNode value = row.get(field);
            if (value != null) {
                reduced.put(field, plain(value));
            }
        }
        return reduced;
    }

    private JsonNode read(String document) {
        if (document == null || document.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(document);
        } catch (RuntimeException e) {
            // The answer of the database could not be read. Nothing of it goes
            // into the log and nothing of it goes to the provider.
            throw new IllegalStateException("the database answer could not be read");
        }
    }

    private static Object plain(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isString()) {
            return node.asString();
        }
        if (node.isIntegralNumber()) {
            return node.asLong();
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        return node.asString();
    }
}
