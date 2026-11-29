package com.skillbridge.backend.sandbox;

import com.skillbridge.backend.api.ai.AiProvider;
import com.skillbridge.backend.api.ai.MockAiProvider;
import com.skillbridge.backend.api.ai.OpenAiCompatibleAiProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-26: A MISCONFIGURATION NEVER FALLS BACK TO THE MOCK.
 *
 * <p>With {@code provider=real} and no api key, the application REFUSES TO
 * START, with a message that names the setting that is missing. It does not
 * start in mock mode, and it does not answer from the mock either: the mock
 * provider is not even registered when the real one is configured.
 */
class AiMisconfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SandboxBackendApplication.class)
            .withPropertyValues(
                    "skillbridge.ai.enabled=true",
                    "skillbridge.sandbox.fixtures-dir=../fixtures");

    @Test
    @DisplayName("T-26: the application refuses to start when the key is missing")
    void theApplicationRefusesToStartWithoutAKey() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=real",
                        "skillbridge.ai.api-key=",
                        "skillbridge.ai.base-url=https://example.invalid/v1")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("SKILLBRIDGE_AI_API_KEY");
                    // The mock provider is nowhere in the failure: nothing was
                    // answered from the mock.
                    assertThat(stackTraceOf(context.getStartupFailure()))
                            .doesNotContain("MockAiProvider");
                });
    }

    @Test
    @DisplayName("T-26: the application refuses to start when the base url is missing")
    void theApplicationRefusesToStartWithoutABaseUrl() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=real",
                        "skillbridge.ai.api-key=a-key-that-is-only-a-test",
                        "skillbridge.ai.base-url=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("SKILLBRIDGE_AI_BASE_URL");
                });
    }

    @Test
    @DisplayName("T-26: the mock provider is not registered when the real one is configured")
    void theMockProviderIsNotRegisteredInRealMode() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=real",
                        "skillbridge.ai.api-key=a-key-that-is-only-a-test",
                        "skillbridge.ai.base-url=https://example.invalid/v1")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeanNamesForType(MockAiProvider.class)).isEmpty();
                    assertThat(context.getBean(AiProvider.class))
                            .isInstanceOf(OpenAiCompatibleAiProvider.class)
                            .isNotInstanceOf(MockAiProvider.class);
                });
    }

    @Test
    @DisplayName("T-26: the mock provider is registered when the mock one is configured")
    void theMockProviderIsRegisteredInMockMode() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=mock",
                        "skillbridge.ai.mock.allow=true",
                        "skillbridge.ai.api-key=",
                        "skillbridge.ai.base-url=")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(AiProvider.class)).isInstanceOf(MockAiProvider.class);
                });
    }

    /**
     * The stack trace of a failure as text. Java 17 has no
     * {@code getStackTraceAsString()} — that arrived with Java 19 — so the
     * trace is walked here.
     */
    private static String stackTraceOf(Throwable failure) {
        StringBuilder text = new StringBuilder();
        for (StackTraceElement element : failure.getStackTrace()) {
            text.append(element).append('\n');
        }
        return text.toString();
    }
}
