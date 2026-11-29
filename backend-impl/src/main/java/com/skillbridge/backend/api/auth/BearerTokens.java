package com.skillbridge.backend.api.auth;

import com.skillbridge.backend.api.ApiException;

/**
 * The one place where an {@code Authorization} header is read.
 *
 * <p><strong>WHY IT IS ONE PLACE</strong><br>
 * The bearer token of a request is the identity of the caller, and the
 * database is the authority that decides what that identity may do. The HTTP
 * layer's only job is to carry the token from the header to the function as a
 * bound parameter — and to refuse a header that is not a bearer token at all,
 * before anything is asked of the database.
 *
 * <p><strong>THE TWO REFUSALS</strong><br>
 * A missing header and a malformed header are both answered with 401, and
 * neither of them says anything about the account: they are refusals of the
 * request's shape, not of its credentials.
 *
 * <p>The token itself is never logged, never echoed and never put into an
 * error message. The refusals below carry a fixed sentence and nothing else.
 *
 * <p><strong>WHY IT IS PUBLIC</strong><br>
 * It lives in the package of the authentication routes, but every route of
 * this API that carries an identity reads its token here: the profile routes
 * do too, and a second reading of the header anywhere else would be a second
 * set of rules for the same thing.
 */
public final class BearerTokens {

    /** The scheme, as RFC 7235 spells it. The comparison ignores the case. */
    private static final String SCHEME = "bearer ";

    private BearerTokens() {
    }

    /**
     * Reads the token out of an {@code Authorization} header.
     *
     * @param header the raw header, or {@code null} when the request has none
     * @return the token, trimmed
     * @throws ApiException when the header is missing or is not a bearer token
     */
    public static String require(String header) {
        if (header == null || header.isBlank()) {
            throw new ApiException("MISSING_AUTHORIZATION_HEADER", 401,
                    "the request needs a bearer token");
        }
        String value = header.trim();
        if (value.length() <= SCHEME.length() || !value.substring(0, SCHEME.length()).equalsIgnoreCase(SCHEME)) {
            throw new ApiException("MALFORMED_AUTHORIZATION_HEADER", 401,
                    "the authorization header is not a bearer token");
        }
        String token = value.substring(SCHEME.length()).trim();
        if (token.isEmpty() || containsWhitespace(token)) {
            throw new ApiException("MALFORMED_AUTHORIZATION_HEADER", 401,
                    "the authorization header is not a bearer token");
        }
        return token;
    }

    private static boolean containsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
