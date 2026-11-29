package com.skillbridge.backend.api;

import java.util.Map;

/**
 * The one shape every failure of this API has.
 *
 * <p>Every error the client can see — a validation failure, a refused
 * business rule, an unknown route, an unexpected failure — arrives in this
 * envelope:
 *
 * <pre>{@code
 * { "error": { "code": "...", "message": "...", "status": 401,
 *              "path": "/api/...", "timestamp": "...", "details": { } } }
 * }</pre>
 *
 * <p>The {@code code} is the SQLSTATE of the database function when there is
 * one, so a client can react to a specific refusal without parsing a
 * sentence. The {@code message} is safe to show: it is the message the
 * database itself wrote, and it never carries a token, a password or a
 * statement.
 */
public record ApiErrorResponse(ErrorBody error) {

    /** The body of the error. */
    public record ErrorBody(
            String code,
            String message,
            int status,
            String path,
            String timestamp,
            Map<String, Object> details) {
    }

    /** Builds the envelope for a failure. */
    public static ApiErrorResponse of(String code, String message, int status, String path,
                                      Map<String, Object> details) {
        return new ApiErrorResponse(new ErrorBody(
                code,
                message,
                status,
                path,
                java.time.Instant.now().toString(),
                details == null ? Map.of() : details));
    }
}
