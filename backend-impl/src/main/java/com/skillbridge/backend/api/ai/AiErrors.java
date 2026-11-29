package com.skillbridge.backend.api.ai;

import com.skillbridge.backend.api.ApiException;

/**
 * THE AI CODES — AI001 to AI007, in one place.
 *
 * <p><strong>THESE ARE APPLICATION CODES, NOT SQLSTATEs</strong><br>
 * They travel from the AI layer through {@link ApiException} into the shared
 * {@link com.skillbridge.backend.api.ApiExceptionHandler}, which shapes them
 * into the project's one error envelope. {@link com.skillbridge.backend.api.SqlStateMapper}
 * is NOT involved and is NOT modified: it maps SQLSTATEs, and these codes have
 * no SQLSTATE.
 *
 * <p><strong>WHY A FACTORY AND NOT A THROW AT EVERY CALL SITE</strong><br>
 * A code, its status and its sentence belong together. If they were written
 * at the call site, one of them could drift away from the other two, and the
 * client would see a code with the wrong status. Here the three are one
 * constant, and the factory is the only way to raise them.
 *
 * <p><strong>THE SENTENCES</strong><br>
 * Every sentence here is written by this project and says nothing about the
 * internals of the server: no SQLSTATE, no SQL text, no token, no key, no
 * member data.
 */
public final class AiErrors {

    /** The request is malformed: a blank question, or a question that is too long. */
    public static final String AI001 = "AI001";

    /** No bearer token, or a token that is not valid. */
    public static final String AI002 = "AI002";

    /** The caller's account is not active. */
    public static final String AI003 = "AI003";

    /** The caller's hourly quota is exhausted. */
    public static final String AI004 = "AI004";

    /** The provider failed, timed out, or answered with something unreadable. */
    public static final String AI005 = "AI005";

    /** The assistant is disabled in this deployment. */
    public static final String AI006 = "AI006";

    /** Anything else. */
    public static final String AI007 = "AI007";

    /** The status of {@link #AI001}. */
    public static final int STATUS_AI001 = 400;

    /** The status of {@link #AI002}. */
    public static final int STATUS_AI002 = 401;

    /** The status of {@link #AI003}. */
    public static final int STATUS_AI003 = 403;

    /** The status of {@link #AI004}. */
    public static final int STATUS_AI004 = 429;

    /** The status of {@link #AI005}. */
    public static final int STATUS_AI005 = 502;

    /** The status of {@link #AI006}. */
    public static final int STATUS_AI006 = 503;

    /** The status of {@link #AI007}. */
    public static final int STATUS_AI007 = 500;

    /** The sentence of {@link #AI001}. */
    public static final String MESSAGE_AI001 = "the question is missing or too long";

    /** The sentence of {@link #AI002}. */
    public static final String MESSAGE_AI002 = "the request needs a valid bearer token";

    /** The sentence of {@link #AI003}. */
    public static final String MESSAGE_AI003 = "the account is not active";

    /** The sentence of {@link #AI004}. */
    public static final String MESSAGE_AI004 = "the assistant's quota for this hour is used up, try later";

    /** The sentence of {@link #AI005}. */
    public static final String MESSAGE_AI005 = "the assistant could not reach its provider";

    /** The sentence of {@link #AI006}. */
    public static final String MESSAGE_AI006 = "the assistant is not available in this deployment";

    /** The sentence of {@link #AI007}. */
    public static final String MESSAGE_AI007 = "the assistant could not answer";

    private AiErrors() {
    }

    /**
     * The refusal of a malformed request.
     *
     * @return the exception to throw
     */
    public static ApiException ai001() {
        return new ApiException(AI001, STATUS_AI001, MESSAGE_AI001);
    }

    /**
     * The refusal of a missing or invalid bearer token.
     *
     * @return the exception to throw
     */
    public static ApiException ai002() {
        return new ApiException(AI002, STATUS_AI002, MESSAGE_AI002);
    }

    /**
     * The refusal of an account that is not active.
     *
     * @return the exception to throw
     */
    public static ApiException ai003() {
        return new ApiException(AI003, STATUS_AI003, MESSAGE_AI003);
    }

    /**
     * The refusal of an exhausted quota.
     *
     * @return the exception to throw
     */
    public static ApiException ai004() {
        return new ApiException(AI004, STATUS_AI004, MESSAGE_AI004);
    }

    /**
     * The refusal of a provider that failed.
     *
     * @return the exception to throw
     */
    public static ApiException ai005() {
        return new ApiException(AI005, STATUS_AI005, MESSAGE_AI005);
    }

    /**
     * The refusal of a deployment in which the assistant is disabled.
     *
     * @return the exception to throw
     */
    public static ApiException ai006() {
        return new ApiException(AI006, STATUS_AI006, MESSAGE_AI006);
    }

    /**
     * The refusal of anything else.
     *
     * @return the exception to throw
     */
    public static ApiException ai007() {
        return new ApiException(AI007, STATUS_AI007, MESSAGE_AI007);
    }
}
