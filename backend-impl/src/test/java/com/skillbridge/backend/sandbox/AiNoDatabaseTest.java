package com.skillbridge.backend.sandbox;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * THE SANDBOX CANNOT REACH A DATABASE.
 *
 * <p>There is no DataSource, there is no JdbcTemplate, and the PostgreSQL
 * driver is not even on the classpath: there is nothing here that COULD open
 * a connection to a database.
 */
@SpringBootTest(classes = SandboxBackendApplication.class, properties = {
        "skillbridge.ai.enabled=true",
        "skillbridge.ai.provider=mock",
        "skillbridge.ai.mock.allow=true",
        "skillbridge.sandbox.fixtures-dir=../fixtures"
})
class AiNoDatabaseTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("there is no DataSource and no JdbcTemplate in the context")
    void thereIsNoDataSourceAndNoJdbcTemplate() {
        assertThat(context.getBeanNamesForType(DataSource.class)).isEmpty();
        assertThat(context.getBeanNamesForType(JdbcTemplate.class)).isEmpty();
    }

    @Test
    @DisplayName("the PostgreSQL driver is not on the classpath")
    void thePostgreSqlDriverIsNotOnTheClasspath() {
        assertThatThrownBy(() -> Class.forName("org.postgresql.Driver"))
                .isInstanceOf(ClassNotFoundException.class);
    }

    @Test
    @DisplayName("the data double of the sandbox is the only gateway")
    void theDataDoubleIsTheOnlyGateway() {
        assertThat(context.getBeanNamesForType(com.skillbridge.backend.api.DatabaseFunctionGateway.class))
                .containsExactly("sandboxDatabaseFunctionGateway");
    }
}
