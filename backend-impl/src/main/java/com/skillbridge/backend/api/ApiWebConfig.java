package com.skillbridge.backend.api;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The two settings of the HTTP layer: where the routes live and who may call
 * them.
 *
 * <p><strong>THE PREFIX</strong><br>
 * Every controller marked {@link RestApi} is served under
 * {@code skillbridge.api.prefix} (default {@code /api}), which is the same
 * default the frontend uses ({@code frontend-app/src/services/apiConfig.js}).
 * The prefix is applied to the handler mappings, not to the servlet context,
 * so the actuator endpoints keep their own paths.
 *
 * <p><strong>THE ORIGINS</strong><br>
 * {@code skillbridge.api.cors-origins} (default: the Vite development server
 * {@code http://localhost:5173}). The origins are listed, never a wildcard:
 * with credentials allowed, a wildcard is refused by the framework anyway,
 * and a named origin is a decision somebody can read. <strong>No production
 * origin is written down here</strong> — it is supplied by the environment of
 * the deployment, because inventing one would be a claim nobody verified.
 */
@Configuration
public class ApiWebConfig implements WebMvcConfigurer {

    private final String prefix;
    private final List<String> allowedOrigins;

    public ApiWebConfig(
            @Value("${skillbridge.api.prefix:/api}") String prefix,
            @Value("${skillbridge.api.cors-origins:http://localhost:5173}") String origins) {
        this.prefix = normalizePrefix(prefix);
        this.allowedOrigins = Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }

    /** The prefix the API routes are served under. */
    public String prefix() {
        return prefix;
    }

    /** The origins allowed to call the API. */
    public List<String> allowedOrigins() {
        return allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.isEmpty()) {
            // No origin was configured: no cross-origin call is allowed at all.
            // An empty list is safer than a wildcard.
            return;
        }
        registry.addMapping(prefix + "/**")
                .allowedOrigins(allowedOrigins.toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "Accept")
                .exposedHeaders("Location")
                .allowCredentials(true)
                .maxAge(3600);
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        if (prefix.isEmpty()) {
            return;
        }
        // The predicate receives the controller type: only the controllers that
        // are marked @RestApi join the API surface.
        configurer.addPathPrefix(prefix,
                controllerType -> controllerType.isAnnotationPresent(RestApi.class));
    }

    private static String normalizePrefix(String value) {
        if (value == null) {
            return "/api";
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (!trimmed.startsWith("/")) {
            trimmed = "/" + trimmed;
        }
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
