package com.skillbridge.backend.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller as part of the public REST surface.
 *
 * <p>The API prefix is applied to the handlers that carry this annotation and
 * to nothing else. That is deliberate: the actuator endpoints
 * ({@code /actuator/health}) must stay where they are, and a controller that
 * somebody forgets to annotate must fail loudly — it will answer on its bare
 * path instead of silently joining the API surface.
 *
 * <p><strong>What this annotation is NOT:</strong> it grants nothing. Every
 * check still happens in the database: the functions of V35 receive the
 * bearer token and decide what the caller may do. This annotation only says
 * where the route lives.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RestApi {
}
