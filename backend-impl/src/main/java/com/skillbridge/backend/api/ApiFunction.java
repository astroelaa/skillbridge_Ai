package com.skillbridge.backend.api;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The approved database functions — the whole allowlist, in one place.
 *
 * <p><strong>WHY THIS IS AN ENUM AND NOT A STRING</strong><br>
 * A gateway that took the name of a function as a parameter could be asked by
 * a client to run <em>anything</em> the database can run. That is a hole
 * with a name on it, so it is not built: the name of the function is a
 * compile-time constant here, the SQL text is derived from that constant,
 * and every value travels as a bound parameter. There is no code path in
 * this project in which a client can choose a function name, and there is no
 * code path in which a value is concatenated into a statement.
 *
 * <p><strong>WHERE THE LIST COMES FROM</strong><br>
 * The fifty-six entries below are exactly the functions that V35 created and
 * granted to the application role — the "exposed application API" — and the
 * fifty-seventh is {@code sb_search_members_v2}, the search of the public
 * catalogue that V36 added. V39 added three of its own —
 * {@code sb_get_member_availability}, {@code sb_get_my_skills} and
 * {@code sb_get_request_counter_offers} — and retired the legacy member
 * search {@code sb_search_members}, which the database revoked and dropped
 * with it. The list therefore holds fifty-nine names. The set was read from
 * the live catalogue ({@code pg_proc} filtered by
 * {@code has_function_privilege('skillbridge_app', …, 'EXECUTE')} and by the
 * extension filter of {@code pg_depend}), and the parameter types are the
 * ones of the V35, V36 and V39 signatures.
 * {@code ApiFunctionAllowlistTest} pins the set, so a change in the database
 * and a change here cannot drift apart silently.
 *
 * <p><strong>THE CALLER IS NEVER THE AUTHORITY</strong><br>
 * Every function that needs an identity takes it as {@code p_token}: the
 * bearer token of the request. The function verifies it, resolves the account
 * and checks what that account may do. Java never decides who the caller is,
 * and Java never accepts a user id as proof of identity.
 */
public enum ApiFunction {

    ACCEPT_REQUEST("sb_accept_request", false, SqlParamType.TEXT, SqlParamType.UUID),
    ADD_TIME_BLOCK("sb_add_time_block", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TIMESTAMPTZ, SqlParamType.TIMESTAMPTZ),
    ADMIN_LIST_DISPUTES("sb_admin_list_disputes", true, SqlParamType.TEXT, SqlParamType.TEXT),
    ADMIN_LIST_USERS("sb_admin_list_users", true, SqlParamType.TEXT, SqlParamType.TEXT, SqlParamType.INTEGER),
    ADMIN_RESOLVE_DISPUTE("sb_admin_resolve_dispute", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TEXT, SqlParamType.TEXT),
    ADMIN_SET_USER_ROLE("sb_admin_set_user_role", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TEXT),
    ADMIN_SET_USER_STATUS("sb_admin_set_user_status", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TEXT, SqlParamType.TEXT),
    ADMIN_STATS("sb_admin_stats", false, SqlParamType.TEXT),
    AUTHENTICATE("sb_authenticate", false, SqlParamType.TEXT, SqlParamType.TEXT),
    CANCEL_SESSION("sb_cancel_session", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TEXT),
    CHANGE_EMAIL("sb_change_email", false, SqlParamType.TEXT, SqlParamType.TEXT, SqlParamType.TEXT),
    CHANGE_PASSWORD("sb_change_password", false, SqlParamType.TEXT, SqlParamType.TEXT, SqlParamType.TEXT),
    CLAIM_DAILY_REWARD("sb_claim_daily_reward", false, SqlParamType.TEXT),
    CLAIM_PROFILE_BONUS("sb_claim_profile_bonus", false, SqlParamType.TEXT),
    CLAIM_WAITING_OPPORTUNITY("sb_claim_waiting_opportunity", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.UUID),
    CLAIM_WELCOME_BONUS("sb_claim_welcome_bonus", false, SqlParamType.TEXT),
    COMPLETE_SESSION("sb_complete_session", false, SqlParamType.TEXT, SqlParamType.UUID),
    COUNTER_REQUEST("sb_counter_request", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.JSONB, SqlParamType.TEXT),
    CREATE_REQUEST("sb_create_request", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.JSONB, SqlParamType.TEXT),
    CUT_OFF_EXCHANGE_TURN("sb_cut_off_exchange_turn", false, SqlParamType.TEXT, SqlParamType.UUID),
    DECLINE_REQUEST("sb_decline_request", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TEXT),
    DELIVER_EXCHANGE_TURN("sb_deliver_exchange_turn", false, SqlParamType.TEXT, SqlParamType.UUID),
    GET_MEMBER_AVAILABILITY("sb_get_member_availability", false, SqlParamType.UUID),
    GET_MY_AVAILABILITY("sb_get_my_availability", true, SqlParamType.TEXT),
    GET_MY_PROFILE("sb_get_my_profile", false, SqlParamType.TEXT),
    GET_MY_SKILLS("sb_get_my_skills", false, SqlParamType.TEXT),
    GET_MY_TIME_BLOCKS("sb_get_my_time_blocks", true, SqlParamType.TEXT),
    GET_MY_WALLET("sb_get_my_wallet", false, SqlParamType.TEXT),
    GET_REQUEST("sb_get_request", false, SqlParamType.TEXT, SqlParamType.UUID),
    GET_REQUEST_COUNTER_OFFERS("sb_get_request_counter_offers", false, SqlParamType.TEXT, SqlParamType.UUID),
    GET_SESSION("sb_get_session", false, SqlParamType.TEXT, SqlParamType.UUID),
    JOIN_WAITING_LIST("sb_join_waiting_list", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.UUID),
    LIST_EXCHANGE_TURNS("sb_list_exchange_turns", true, SqlParamType.TEXT, SqlParamType.UUID),
    LIST_MY_DISPUTES("sb_list_my_disputes", true, SqlParamType.TEXT),
    LIST_MY_NOTIFICATIONS("sb_list_my_notifications", true, SqlParamType.TEXT, SqlParamType.INTEGER),
    LIST_MY_REQUESTS("sb_list_my_requests", true, SqlParamType.TEXT, SqlParamType.TEXT),
    LIST_MY_SESSIONS("sb_list_my_sessions", true, SqlParamType.TEXT, SqlParamType.TEXT),
    LIST_MY_TRANSACTIONS("sb_list_my_transactions", true, SqlParamType.TEXT, SqlParamType.INTEGER, SqlParamType.INTEGER),
    LIST_MY_WAITING_ENTRIES("sb_list_my_waiting_entries", true, SqlParamType.TEXT),
    LIST_PUBLIC_REVIEWS("sb_list_public_reviews", true, SqlParamType.UUID),
    LOGOUT("sb_logout", false, SqlParamType.TEXT),
    MARK_ALL_NOTIFICATIONS_READ("sb_mark_all_notifications_read", false, SqlParamType.TEXT),
    MARK_NOTIFICATION_READ("sb_mark_notification_read", false, SqlParamType.TEXT, SqlParamType.UUID),
    RAISE_DISPUTE("sb_raise_dispute", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TEXT, SqlParamType.TEXT_ARRAY),
    RATE_SESSION("sb_rate_session", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.SMALLINT, SqlParamType.TEXT_ARRAY, SqlParamType.TEXT),
    REFRESH_ACCESS_TOKEN("sb_refresh_access_token", false, SqlParamType.TEXT),
    REGISTER_USER("sb_register_user", false, SqlParamType.TEXT, SqlParamType.TEXT, SqlParamType.TEXT),
    REMOVE_TIME_BLOCK("sb_remove_time_block", false, SqlParamType.TEXT, SqlParamType.UUID),
    REQUEST_EMAIL_VERIFICATION("sb_request_email_verification", false, SqlParamType.TEXT),
    RESCHEDULE_SESSION("sb_reschedule_session", false, SqlParamType.TEXT, SqlParamType.UUID, SqlParamType.TIMESTAMPTZ, SqlParamType.TIMESTAMPTZ),
    SAVE_MY_AVAILABILITY("sb_save_my_availability", false, SqlParamType.TEXT, SqlParamType.JSONB),
    SEARCH_MEMBERS_V2("sb_search_members_v2", false, SqlParamType.TEXT, SqlParamType.TEXT, SqlParamType.TEXT,
            SqlParamType.NUMERIC, SqlParamType.TEXT, SqlParamType.TEXT, SqlParamType.INTEGER, SqlParamType.INTEGER),
    SET_MY_SKILLS("sb_set_my_skills", false, SqlParamType.TEXT, SqlParamType.JSONB),
    SETTLE_SESSION("sb_settle_session", false, SqlParamType.TEXT, SqlParamType.UUID),
    START_SESSION("sb_start_session", false, SqlParamType.TEXT, SqlParamType.UUID),
    UNREAD_NOTIFICATION_COUNT("sb_unread_notification_count", false, SqlParamType.TEXT),
    UPDATE_PROFILE("sb_update_profile", false, SqlParamType.TEXT, SqlParamType.JSONB),
    VERIFY_EMAIL_TOKEN("sb_verify_email_token", false, SqlParamType.TEXT),
    WITHDRAW_WAITING_ENTRY("sb_withdraw_waiting_entry", false, SqlParamType.TEXT, SqlParamType.UUID);

    private final String functionName;
    private final boolean returnsSet;
    private final List<SqlParamType> paramTypes;

    ApiFunction(String functionName, boolean returnsSet, SqlParamType... paramTypes) {
        this.functionName = functionName;
        this.returnsSet = returnsSet;
        this.paramTypes = List.of(paramTypes);
    }

    /** The name of the PostgreSQL function. */
    public String functionName() {
        return functionName;
    }

    /** Whether the function returns a set of rows ({@code SETOF jsonb}). */
    public boolean returnsSet() {
        return returnsSet;
    }

    /** The types of the parameters, in order. */
    public List<SqlParamType> paramTypes() {
        return paramTypes;
    }

    /**
     * The statement that calls this function.
     *
     * <p>It is built from the constants of this enum alone: the function name
     * and one placeholder per parameter. No value ever reaches this string.
     */
    public String sql() {
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < paramTypes.size(); i++) {
            if (i > 0) {
                placeholders.append(", ");
            }
            placeholders.append('?');
        }
        return "SELECT public." + functionName + "(" + placeholders + ")";
    }

    /** The approved function names, for tests and for diagnostics. */
    public static List<String> approvedNames() {
        return Collections.unmodifiableList(
                Arrays.stream(values()).map(ApiFunction::functionName).toList());
    }
}
