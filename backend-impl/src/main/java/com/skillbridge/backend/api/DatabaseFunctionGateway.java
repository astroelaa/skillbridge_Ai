package com.skillbridge.backend.api;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The one door to the business logic.
 *
 * <p>Every call goes to a function of {@link ApiFunction} — the approved
 * list — and every value goes as a bound parameter. The statement text is
 * derived from the enum and nothing else, so there is no path in which a
 * value changes the statement, and no path in which a client chooses the
 * function.
 *
 * <p><strong>WHAT COMES BACK</strong><br>
 * The functions of V35 return {@code jsonb}. The JSON text is returned
 * exactly as the database produced it: the shapes in the database are the
 * shapes the frontend already expects (camelCase, the same field names as
 * the mock data), so translating them again in Java would be a chance to
 * introduce a second, weaker truth. The controller hands the document on
 * unchanged.
 *
 * <p><strong>WHAT HAPPENS WHEN A FUNCTION REFUSES</strong><br>
 * The functions raise exceptions with their own SQLSTATE (SB064, SB091, …).
 * The gateway lets the {@link SQLException} travel up — wrapped by Spring
 * into a {@code DataAccessException} — and
 * {@link org.springframework.dao.DataAccessException} handling in
 * {@link ApiExceptionHandler} turns the SQLSTATE into an HTTP status through
 * {@link SqlStateMapper}. The business decision therefore stays in the
 * database, and the translation stays in one table.
 */
@Component
public class DatabaseFunctionGateway {

    private final JdbcTemplate jdbc;

    public DatabaseFunctionGateway(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Calls a function that returns one document.
     *
     * @param function the approved function
     * @param values   the bound values, in the order of the signature
     * @return the JSON text, or {@code null} when the function returned no row
     */
    public String callOne(ApiFunction function, Object... values) {
        List<String> rows = execute(function, values);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Calls a function that returns a set of documents.
     *
     * @param function the approved function
     * @param values   the bound values, in the order of the signature
     * @return the JSON texts, one per row
     */
    public List<String> callMany(ApiFunction function, Object... values) {
        return execute(function, values);
    }

    private List<String> execute(ApiFunction function, Object[] values) {
        if (values.length != function.paramTypes().size()) {
            throw new IllegalArgumentException(
                    function.functionName() + " takes " + function.paramTypes().size()
                            + " parameters, but " + values.length + " were given");
        }
        return jdbc.execute((ConnectionCallback<List<String>>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(function.sql())) {
                bind(connection, statement, function, values);
                try (ResultSet resultSet = statement.executeQuery()) {
                    List<String> documents = new ArrayList<>();
                    while (resultSet.next()) {
                        documents.add(resultSet.getString(1));
                    }
                    return documents;
                }
            }
            // The SQLException is not caught: it travels out of the callback and
            // JdbcTemplate turns it into a DataAccessException that keeps the
            // SQLSTATE in its cause. That is what the handler reads.
        });
    }

    private void bind(Connection connection, PreparedStatement statement,
                      ApiFunction function, Object[] values) throws SQLException {
        List<SqlParamType> types = function.paramTypes();
        for (int i = 0; i < types.size(); i++) {
            Object value = values[i];
            int index = i + 1;
            switch (types.get(i)) {
                case TEXT -> {
                    if (value == null) {
                        statement.setNull(index, Types.VARCHAR);
                    } else {
                        statement.setString(index, value.toString());
                    }
                }
                case UUID -> {
                    if (value == null) {
                        statement.setNull(index, Types.OTHER);
                    } else {
                        statement.setObject(index, value, Types.OTHER);
                    }
                }
                case INTEGER -> {
                    if (value == null) {
                        statement.setNull(index, Types.INTEGER);
                    } else {
                        statement.setInt(index, ((Number) value).intValue());
                    }
                }
                case SMALLINT -> {
                    if (value == null) {
                        statement.setNull(index, Types.SMALLINT);
                    } else {
                        statement.setShort(index, ((Number) value).shortValue());
                    }
                }
                case NUMERIC -> {
                    if (value == null) {
                        statement.setNull(index, Types.NUMERIC);
                    } else {
                        statement.setBigDecimal(index, new BigDecimal(value.toString()));
                    }
                }
                case BOOLEAN -> {
                    if (value == null) {
                        statement.setNull(index, Types.BOOLEAN);
                    } else {
                        statement.setBoolean(index, (Boolean) value);
                    }
                }
                case TIMESTAMPTZ -> {
                    if (value == null) {
                        statement.setNull(index, Types.TIMESTAMP_WITH_TIMEZONE);
                    } else {
                        statement.setObject(index, value, Types.TIMESTAMP_WITH_TIMEZONE);
                    }
                }
                case JSONB -> {
                    if (value == null) {
                        statement.setNull(index, Types.OTHER);
                    } else {
                        statement.setObject(index, value.toString(), Types.OTHER);
                    }
                }
                case TEXT_ARRAY -> {
                    if (value == null) {
                        statement.setNull(index, Types.ARRAY);
                    } else {
                        statement.setArray(index, connection.createArrayOf("text", (String[]) value));
                    }
                }
            }
        }
    }
}
