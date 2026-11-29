package com.skillbridge.backend.sandbox;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.skillbridge.backend.api.ApiFunction;
import com.skillbridge.backend.api.DatabaseFunctionGateway;

import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * THE DATA DOUBLE OF THE SANDBOX — the gateway, answered from the fixtures.
 *
 * <p><strong>WHY IT IS A SUBCLASS AND NOT A NEW CLASS</strong><br>
 * The AI package is written to be copied into the production project
 * UNCHANGED, and it asks for the concrete {@link DatabaseFunctionGateway}. This
 * class therefore IS a gateway: it extends the very class of the project and
 * overrides the two methods that reach the database. The same code compiles
 * and runs in production, where the parent class does the real work.
 *
 * <p><strong>THE FOUR FUNCTIONS IT ANSWERS</strong><br>
 * Only the four tier-1 functions of the AI context, and only for the caller
 * the token belongs to:
 * <ul>
 *   <li>{@code GET_MY_SKILLS} — the document {@code {"skills": [...]}};</li>
 *   <li>{@code LIST_MY_REQUESTS} — one document per row;</li>
 *   <li>{@code LIST_MY_SESSIONS} — one document per row;</li>
 *   <li>{@code GET_MY_WALLET} — the document of the wallet.</li>
 * </ul>
 * The shapes are the shapes the real functions answer with, so the context
 * builder reads the fixtures through exactly the same code it reads the
 * database through.
 *
 * <p><strong>THE TWO REFUSALS</strong><br>
 * A token the sandbox does not know carries SQLSTATE {@code SB079}, and a
 * caller whose account is not active carries SQLSTATE {@code SB062} — the
 * very states of the database. The rule stays in the data access layer, and
 * the AI layer only translates it.
 *
 * <p><strong>EVERYTHING ELSE REFUSES</strong><br>
 * Every other function of the enum — the ledger, the disputes, the exchange
 * turns, the profile and every administrative function — throws. It is a
 * HARD FAILURE and not an empty answer: a violation of the allowlist must be
 * a failing test and never a silent success.
 *
 * <p><strong>THE DETECTOR</strong><br>
 * Every call that reaches this class is RECORDED — the refused ones too, and
 * they are recorded before the refusal is raised. The record is what lets a
 * test say "the assistant called exactly these four functions and no other",
 * instead of inferring it from the absence of a failure. A boundary that can
 * only be tested by "nothing blew up" is a boundary nobody proved.
 */
@Component
public class SandboxDatabaseFunctionGateway extends DatabaseFunctionGateway {

    /** The SQLSTATE of the database for a token it cannot resolve. */
    private static final String STATE_TOKEN = "SB079";

    /** The SQLSTATE of the database for an account that is not active. */
    private static final String STATE_ACCOUNT_NOT_ACTIVE = "SB062";

    /** The four functions of the AI context. Nothing else is answerable. */
    private static final Set<ApiFunction> ALLOWED = Set.of(
            ApiFunction.GET_MY_SKILLS,
            ApiFunction.LIST_MY_REQUESTS,
            ApiFunction.LIST_MY_SESSIONS,
            ApiFunction.GET_MY_WALLET);

    private final SandboxFixtures fixtures;
    private final ObjectMapper mapper;

    /** Every function this class was asked for, the refused ones included. */
    private final List<ApiFunction> called = new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * @param fixtures the synthetic data of the sandbox
     * @param mapper   the JSON writer of the project
     */
    public SandboxDatabaseFunctionGateway(SandboxFixtures fixtures, ObjectMapper mapper) {
        super(null);
        this.fixtures = fixtures;
        this.mapper = mapper;
    }

    @Override
    public String callOne(ApiFunction function, Object... values) {
        called.add(function);
        JsonNode caller = caller(function, values);
        return switch (function) {
            case GET_MY_SKILLS -> mapper.writeValueAsString(Map.of("skills", caller.get("skills")));
            case GET_MY_WALLET -> mapper.writeValueAsString(caller.get("wallet"));
            default -> throw forbidden(function);
        };
    }

    @Override
    public List<String> callMany(ApiFunction function, Object... values) {
        called.add(function);
        JsonNode caller = caller(function, values);
        return switch (function) {
            case LIST_MY_REQUESTS -> documents(caller.get("requests"));
            case LIST_MY_SESSIONS -> documents(caller.get("sessions"));
            default -> throw forbidden(function);
        };
    }

    /**
     * THE FUNCTIONS THIS CLASS WAS ASKED FOR — the detector of the allowlist.
     *
     * @return every function that was called, the refused ones included, in
     *         the order they were called
     */
    public List<ApiFunction> called() {
        return List.copyOf(called);
    }

    /**
     * The functions this class was asked for, without repetitions.
     *
     * @return the distinct functions that were called
     */
    public Set<ApiFunction> calledDistinct() {
        return Set.copyOf(called);
    }

    /**
     * Forgets the recorded calls.
     */
    public void resetCalls() {
        called.clear();
    }

    /**
     * The caller of the token, after the two refusals have been raised.
     */
    private JsonNode caller(ApiFunction function, Object... values) {
        if (!ALLOWED.contains(function)) {
            throw forbidden(function);
        }
        String token = values != null && values.length > 0 && values[0] instanceof String value ? value : null;
        JsonNode caller = fixtures.caller(token);
        if (caller == null) {
            throw new UncategorizedSQLException("sb_require_actor", STATE_TOKEN,
                    new SQLException("the token is empty or malformed", STATE_TOKEN));
        }
        if (!"active".equals(caller.path("status").asString())) {
            throw new UncategorizedSQLException("sb_require_actor", STATE_ACCOUNT_NOT_ACTIVE,
                    new SQLException("the account is not active", STATE_ACCOUNT_NOT_ACTIVE));
        }
        return caller;
    }

    /**
     * One document per row, as the functions of the database answer.
     */
    private List<String> documents(JsonNode rows) {
        List<String> documents = new java.util.ArrayList<>();
        if (rows == null || !rows.isArray()) {
            return documents;
        }
        for (JsonNode row : rows) {
            documents.add(mapper.writeValueAsString(row));
        }
        return documents;
    }

    /**
     * The refusal of a function that is not in the allowlist.
     */
    private static UnsupportedOperationException forbidden(ApiFunction function) {
        return new UnsupportedOperationException(
                "the function " + function.functionName() + " is not in the allowlist of the AI context");
    }
}
