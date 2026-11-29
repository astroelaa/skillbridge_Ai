package com.skillbridge.backend.api;

import java.util.Map;

/**
 * A refusal the HTTP layer raises itself.
 *
 * <p>The database functions refuse by raising an exception with their own
 * SQLSTATE; those arrive as {@link org.springframework.dao.DataAccessException}
 * and are translated by {@link ApiExceptionHandler}. This exception is for
 * the refusals the HTTP layer owns — a missing bearer token, a malformed
 * request — and it carries the same envelope.
 */
public class ApiException extends RuntimeException {

    private final String code;
    private final int status;
    private final transient Map<String, Object> details;

    public ApiException(String code, int status, String message) {
        this(code, status, message, Map.of());
    }

    public ApiException(String code, int status, String message, Map<String, Object> details) {
        super(message);
        this.code = code;
        this.status = status;
        this.details = details == null ? Map.of() : details;
    }

    /** The stable machine-readable code of this refusal. */
    public String code() {
        return code;
    }

    /** The HTTP status this refusal is reported with. */
    public int status() {
        return status;
    }

    /** The extra fields of this refusal, if any. */
    public Map<String, Object> details() {
        return details;
    }
}
