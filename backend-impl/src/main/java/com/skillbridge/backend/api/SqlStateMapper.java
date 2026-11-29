package com.skillbridge.backend.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The translation table from the database's SQLSTATE to an HTTP status.
 *
 * <p><strong>WHERE THE TABLE COMES FROM</strong><br>
 * Every code below was read out of the two migration files that define the
 * business behaviour — {@code V34__security_primitives_and_enums.sql} and
 * {@code V35__application_api_and_privilege_cutdown.sql}. Collecting the
 * {@code RAISE EXCEPTION … USING ERRCODE = 'SB…'} statements of those two
 * files yields <strong>exactly forty-eight</strong> distinct codes. The three
 * remaining entries — {@code SB095}, {@code SB096} and {@code SB097} — are
 * raised by the self-check of V35 <em>without</em> an {@code USING ERRCODE}
 * clause, so PostgreSQL gives them {@code P0001} and they can never reach a
 * client as themselves; they are mapped all the same, so that a failure of
 * the privilege cutover has a sentence of its own if it ever travels this way.
 * The table has exactly fifty-one entries: no more, no less. A code that is
 * not in this table is not translated — it becomes a generic 500, so an
 * unknown failure can never borrow the meaning of a known one.
 *
 * <p><strong>WHY THE CODES ARE STABLE</strong><br>
 * They are not HTTP codes and they are not messages: they are the contract
 * between the database and this layer. A client reacts to {@code SB064}
 * ("the address or the password is not correct") as "the credentials are
 * wrong", not as "something went wrong".
 *
 * <p><strong>THE MESSAGES</strong><br>
 * The message of a mapped code is the one the database itself writes. The
 * copy in this table is the fallback for the cases where the database
 * returned no message of its own. Neither carries a token, a password or a
 * statement.
 */
public final class SqlStateMapper {

    /** The status of a failure that is not in the table. */
    public static final int UNKNOWN_STATUS = 500;

    /** The code of a failure that is not in the table. */
    public static final String UNKNOWN_CODE = "INTERNAL_ERROR";

    /** The message of a failure that is not in the table. */
    public static final String UNKNOWN_MESSAGE = "the request could not be completed";

    /** One translation. */
    public record Mapping(String code, int status, String message) {
    }

    private static final Map<String, Mapping> MAPPINGS = build();

    private SqlStateMapper() {
    }

    private static Map<String, Mapping> build() {
        Map<String, Mapping> map = new LinkedHashMap<>();

        // ── availability and the calendar ───────────────────────────────────
        put(map, "SB007", 409, "the date is both closed and has open windows");
        put(map, "SB008", 409, "the availability writes require READ COMMITTED or SERIALIZABLE");

        // ── the ledger ─────────────────────────────────────────────────────
        put(map, "SB030", 422, "a movement of zero is not a movement");
        put(map, "SB031", 404, "there is no wallet for this account");
        put(map, "SB032", 409, "not enough credits for this movement");
        put(map, "SB033", 409, "the ledger is append-only and refuses a change");

        // ── sessions and the exchange ──────────────────────────────────────
        put(map, "SB040", 422, "only the per_turn exchange settlement scope is implemented");
        put(map, "SB041", 404, "the session does not exist");
        put(map, "SB042", 422, "a session may not be settled with the same account on both sides");
        put(map, "SB043", 409, "the session is not completed, or it has an open dispute");
        put(map, "SB044", 404, "the exchange turn belongs to an unknown session");
        put(map, "SB045", 403, "the exchange turn belongs to the other side");
        put(map, "SB046", 422, "the two sides of an exchange may not be the same account");

        // ── the account and the credentials ────────────────────────────────
        put(map, "SB062", 403, "the account is not active");
        put(map, "SB063", 422, "the request is not valid");
        put(map, "SB064", 401, "the address or the password is not correct");
        put(map, "SB065", 401, "the current password is not correct");
        put(map, "SB066", 409, "that email address is already registered");
        put(map, "SB069", 400, "this token does not verify this address");

        // ── the negotiation ────────────────────────────────────────────────
        put(map, "SB070", 409, "the request is in a state that cannot be answered");
        put(map, "SB071", 409, "this proposal already carries a counter offer in this round");
        put(map, "SB072", 409, "the exchange turn is not in a state that allows this");
        put(map, "SB073", 409, "only a completed session can be rated");
        put(map, "SB075", 409, "the exchange turn is not in a state that allows this yet");

        // ── the token ──────────────────────────────────────────────────────
        put(map, "SB079", 401, "the token is empty or malformed");
        put(map, "SB080", 401, "the token is not canonical base64url");
        put(map, "SB081", 401, "the token repeats a key or misses one");
        put(map, "SB082", 401, "the token is not an HS256 JWT");
        put(map, "SB083", 401, "the token was not issued by this application");
        put(map, "SB084", 401, "the token carries a claim that is not an integer");
        put(map, "SB085", 401, "the token has been revoked");
        put(map, "SB086", 401, "the signature does not match");
        put(map, "SB087", 401, "the signature is not 32 bytes long");
        put(map, "SB088", 401, "there is no such account");
        // SB089 is a server-side misconfiguration: the signing secret is
        // absent, empty or too short. It is not the caller's fault.
        put(map, "SB089", 500, "the signing secret is not configured correctly");

        // ── the administrator ──────────────────────────────────────────────
        put(map, "SB090", 409, "the last active administrator cannot be removed");
        put(map, "SB091", 403, "the caller is not an administrator");
        put(map, "SB092", 403, "there is no such account, or the caller does not take part");
        put(map, "SB093", 500, "a setting the request needs is not configured");
        put(map, "SB094", 422, "at most twelve skills may be listed");

        // ── the self-check of V35 (a server-side failure) ──────────────────
        put(map, "SB095", 500, "the privilege cutover is not in the state it must be");
        put(map, "SB096", 500, "the privilege cutover is not in the state it must be");
        put(map, "SB097", 500, "the privilege cutover is not in the state it must be");

        // ── the waiting list ───────────────────────────────────────────────
        put(map, "SB401", 404, "the waiting-list entry does not exist");
        put(map, "SB402", 409, "the waiting-list entry is not eligible");
        put(map, "SB403", 409, "the waiting-list queue changed under the request");
        put(map, "SB404", 404, "the opportunity does not exist");
        put(map, "SB405", 409, "the opportunity is not open");
        put(map, "SB406", 409, "the opportunity was claimed by a concurrent request");
        put(map, "SB407", 409, "the waiting-list entry changed under the request");
        put(map, "SB409", 409, "the waiting list is full for this instructor and skill");

        return Collections.unmodifiableMap(map);
    }

    private static void put(Map<String, Mapping> map, String code, int status, String message) {
        map.put(code, new Mapping(code, status, message));
    }

    /**
     * The translation of a SQLSTATE.
     *
     * @param sqlState the SQLSTATE, for example {@code SB064}
     * @return the mapping, or the generic one when the code is not known
     */
    public static Mapping map(String sqlState) {
        if (sqlState == null) {
            return new Mapping(UNKNOWN_CODE, UNKNOWN_STATUS, UNKNOWN_MESSAGE);
        }
        Mapping mapping = MAPPINGS.get(sqlState);
        if (mapping != null) {
            return mapping;
        }
        return new Mapping(UNKNOWN_CODE, UNKNOWN_STATUS, UNKNOWN_MESSAGE);
    }

    /** Whether the SQLSTATE is one of the verified codes. */
    public static boolean isKnown(String sqlState) {
        return sqlState != null && MAPPINGS.containsKey(sqlState);
    }

    /** The verified codes. */
    public static Set<String> knownStates() {
        return MAPPINGS.keySet();
    }

    /** The whole table, in the order it was written. */
    public static Map<String, Mapping> mappings() {
        return MAPPINGS;
    }
}
