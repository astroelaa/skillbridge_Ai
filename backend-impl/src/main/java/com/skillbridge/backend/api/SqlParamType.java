package com.skillbridge.backend.api;

import java.sql.Types;

/**
 * The parameter types the database functions are called with.
 *
 * <p>The type is part of the <em>call</em>, not of the value: every value
 * that reaches the database is bound as a parameter of the declared type, so
 * a value can never change the shape of the statement.
 *
 * <p>The types are the ones the V34/V35 signatures use. {@code JSONB} and
 * {@code UUID} are bound with {@link Types#OTHER}: PostgreSQL receives them
 * as "unspecified" and coerces them to the type the function declares, which
 * is how a JSON document and a UUID travel to a {@code jsonb}/{@code uuid}
 * parameter without ever appearing in the statement text.
 */
public enum SqlParamType {

    /** A text parameter. */
    TEXT(Types.VARCHAR),

    /** A UUID parameter. */
    UUID(Types.OTHER),

    /** An integer parameter. */
    INTEGER(Types.INTEGER),

    /** A smallint parameter (a score, a limit). */
    SMALLINT(Types.SMALLINT),

    /**
     * A numeric parameter — a rating.
     *
     * <p>The rating of a member is a {@code DECIMAL(2,1)} in the database, so
     * it travels as a {@code NUMERIC} and never as a double: the value the
     * server compares with is the value the client wrote.
     */
    NUMERIC(Types.NUMERIC),

    /** A boolean parameter. */
    BOOLEAN(Types.BOOLEAN),

    /** A timestamp with time zone parameter. */
    TIMESTAMPTZ(Types.TIMESTAMP_WITH_TIMEZONE),

    /** A JSON document parameter. */
    JSONB(Types.OTHER),

    /** An array of text parameters. */
    TEXT_ARRAY(Types.ARRAY);

    private final int jdbcType;

    SqlParamType(int jdbcType) {
        this.jdbcType = jdbcType;
    }

    /** The {@link java.sql.Types} constant this parameter is bound with. */
    public int jdbcType() {
        return jdbcType;
    }
}
