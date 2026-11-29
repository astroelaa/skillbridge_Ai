package com.skillbridge.backend.sandbox;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * THE SANDBOX APPLICATION — the same AI, with no database at all.
 *
 * <p><strong>THERE IS NO DATASOURCE</strong><br>
 * The auto-configuration of the DataSource is excluded — which is what
 * {@code spring.autoconfigure.exclude} does — so no DataSource, no connection
 * pool and no driver exist in this application. The PostgreSQL driver is not
 * even on the classpath: nothing here can reach a database because there is
 * nothing here that could reach one.
 *
 * <p><strong>THE GATEWAY IS EXCLUDED FROM THE SCAN</strong><br>
 * The vendored {@link com.skillbridge.backend.api.DatabaseFunctionGateway} is
 * a component that needs a {@code JdbcTemplate}, and a JdbcTemplate needs a
 * DataSource. It is therefore excluded from the scan by an EXCLUDE FILTER —
 * a filter on the exact class, so that the sandbox's own subclass of it is
 * not excluded with it — and the sandbox registers
 * {@link SandboxDatabaseFunctionGateway} instead, which answers from the
 * fixtures.
 *
 * <p><strong>THE AI PACKAGE IS SCANNED NORMALLY</strong><br>
 * {@code com.skillbridge.backend.api.ai} is scanned like every other
 * package, and so are the vendored contract classes of
 * {@code com.skillbridge.backend.api}: the exception handler that shapes the
 * one envelope, the prefix that serves the routes under {@code /api}, and the
 * shared gateway and enum the AI package is written against.
 */
@SpringBootApplication(
        scanBasePackages = "com.skillbridge.backend.sandbox",
        exclude = DataSourceAutoConfiguration.class)
@ComponentScan(
        basePackages = {"com.skillbridge.backend.api", "com.skillbridge.backend.sandbox"},
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.REGEX,
                pattern = "com\\.skillbridge\\.backend\\.api\\.DatabaseFunctionGateway"))
public class SandboxBackendApplication {

    /**
     * Starts the sandbox.
     *
     * @param args the arguments of the command line
     */
    public static void main(String[] args) {
        SpringApplication.run(SandboxBackendApplication.class, args);
    }
}
