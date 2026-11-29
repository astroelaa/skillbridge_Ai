package com.skillbridge.backend.api;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The one place where a failure becomes an HTTP response.
 *
 * <p>Everything the client can see as a failure leaves through here, in the
 * envelope of {@link ApiErrorResponse}. There is no second path: a controller
 * that throws is answered by this class.
 *
 * <p><strong>THE DATABASE DECIDES</strong><br>
 * The functions of V35 refuse by raising an exception with their own
 * SQLSTATE. That SQLSTATE travels up through Spring's
 * {@code DataAccessException} and is translated here through
 * {@link SqlStateMapper} — the only place in the project that decides what a
 * refusal means over HTTP. An unknown SQLSTATE becomes a generic 500 with a
 * generic message: it may never borrow the meaning of a known one, and the
 * statement that failed may never reach the client.
 *
 * <p><strong>WHAT IS NEVER LOGGED</strong><br>
 * No access token, no refresh token, no password, no email-verification
 * token, no request body, no {@code Authorization} header. The log line of a
 * database refusal carries the SQLSTATE and the class of the exception; the
 * message of the database is only used when the SQLSTATE is one of the
 * verified codes, because then it is a message this project wrote.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** A refusal this layer raised itself. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException e, HttpServletRequest request) {
        log.warn("api refusal code={} status={} path={}", e.code(), e.status(), request.getRequestURI());
        return envelope(e.code(), e.status(), e.getMessage(), request.getRequestURI(), e.details());
    }

    /** A refusal the database made. */
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleDataAccess(DataAccessException e, HttpServletRequest request) {
        SQLException sqlState = findSqlState(e);
        String state = sqlState == null ? null : sqlState.getSQLState();
        SqlStateMapper.Mapping mapping = SqlStateMapper.map(state);

        if (SqlStateMapper.isKnown(state)) {
            // The message is the one the database wrote, and it is a message
            // this project wrote. It carries no token and no statement.
            String message = clientMessage(sqlState, mapping);
            log.warn("database refusal sqlstate={} status={} path={}", state, mapping.status(), request.getRequestURI());
            return envelope(mapping.code(), mapping.status(), message, request.getRequestURI(), Map.of());
        }

        // An unknown failure: the class and the SQLSTATE are enough to find
        // it, and nothing else leaves this method.
        log.error("unmapped database failure sqlstate={} type={} path={}",
                state, e.getClass().getName(), request.getRequestURI());
        return envelope(SqlStateMapper.UNKNOWN_CODE, SqlStateMapper.UNKNOWN_STATUS,
                SqlStateMapper.UNKNOWN_MESSAGE, request.getRequestURI(), Map.of());
    }

    /** A body that did not pass the bean validation. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException e,
                                                             HttpServletRequest request) {
        Map<String, Object> details = new LinkedHashMap<>();
        for (FieldError error : e.getBindingResult().getFieldErrors()) {
            details.put(error.getField(), error.getDefaultMessage());
        }
        log.warn("validation failure path={} fields={}", request.getRequestURI(), details.keySet());
        return envelope("VALIDATION_ERROR", HttpStatus.BAD_REQUEST.value(),
                "the request body is not valid", request.getRequestURI(), details);
    }

    /** A body that could not be read at all. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadable(HttpMessageNotReadableException e,
                                                             HttpServletRequest request) {
        log.warn("unreadable body path={}", request.getRequestURI());
        return envelope("MALFORMED_REQUEST", HttpStatus.BAD_REQUEST.value(),
                "the request body could not be read", request.getRequestURI(), Map.of());
    }

    /**
     * Everything else.
     *
     * <p>Spring's own refusals (a wrong method, an unsupported media type, an
     * unknown route) carry their own status; that status is kept, and the
     * message is replaced by a generic one so that nothing about the server
     * internals travels to the client.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception e, HttpServletRequest request) {
        if (e instanceof ErrorResponse errorResponse) {
            int status = errorResponse.getStatusCode().value();
            log.warn("request refused status={} type={} path={}",
                    status, e.getClass().getName(), request.getRequestURI());
            return envelope("HTTP_" + status, status, reasonFor(status),
                    request.getRequestURI(), Map.of());
        }
        log.error("unexpected failure type={} path={}", e.getClass().getName(), request.getRequestURI());
        return envelope(SqlStateMapper.UNKNOWN_CODE, SqlStateMapper.UNKNOWN_STATUS,
                SqlStateMapper.UNKNOWN_MESSAGE, request.getRequestURI(), Map.of());
    }

    private static ResponseEntity<ApiErrorResponse> envelope(String code, int status, String message,
                                                              String path, Map<String, Object> details) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(code, message, status, path, details));
    }

    /** The SQLSTATE of the failure, found in the chain of causes. */
    private static SQLException findSqlState(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException sqlException) {
                return sqlException;
            }
            current = current.getCause();
        }
        return null;
    }

    /**
     * The sentence the client is given for a refusal of the database.
     *
     * <p><strong>WHY THE SERVER'S CONTEXT IS CUT OFF</strong><br>
     * The message of a refused statement is not only the sentence of the
     * {@code RAISE}: PostgreSQL appends its own context to it — the
     * {@code "Where: … line 30 at RAISE"} block. That block is the server's
     * text, and it is <strong>not the same for two refusals of the same
     * kind</strong>: the line number is the line of the {@code RAISE} that
     * was reached.
     *
     * <p>That difference is a leak. {@code sb_authenticate} refuses an unknown
     * address on one line and a wrong password on another, and the raw message
     * of the two refusals therefore differs — which tells a caller whether the
     * account exists, exactly what the function goes to such lengths to hide
     * (it even spends the same time on both). Only the first line is kept:
     * the sentence this project wrote, the same one for the same refusal.
     *
     * <p>The fallback of the table is used when the database wrote no message
     * of its own.
     */
    private static String clientMessage(SQLException sqlState, SqlStateMapper.Mapping mapping) {
        String raw = sqlState.getMessage();
        if (raw == null || raw.isBlank()) {
            return mapping.message();
        }
        String first = raw.split("\\R", 2)[0].trim();
        if (first.regionMatches(true, 0, "ERROR:", 0, "ERROR:".length())) {
            first = first.substring("ERROR:".length()).trim();
        }
        return first.isEmpty() ? mapping.message() : first;
    }

    private static String reasonFor(int status) {
        return switch (status) {
            case 400 -> "the request is not valid";
            case 401 -> "the request needs a valid bearer token";
            case 403 -> "the request is not allowed";
            case 404 -> "there is nothing at this path";
            case 405 -> "this method is not allowed here";
            case 415 -> "this media type is not accepted";
            default -> "the request could not be completed";
        };
    }
}
