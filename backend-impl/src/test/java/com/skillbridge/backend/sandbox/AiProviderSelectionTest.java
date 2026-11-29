package com.skillbridge.backend.sandbox;

import com.skillbridge.backend.api.ai.AiProvider;
import com.skillbridge.backend.api.ai.MockAiProvider;
import com.skillbridge.backend.api.ai.OpenAiCompatibleAiProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-29: THE PROVIDER IS CHOSEN, NEVER DEFAULTED.
 *
 * <p>Four configurations are checked here, and each of them is a rule of the
 * handoff:
 *
 * <ol>
 *   <li><strong>NO PROVIDER</strong> — a deployment that starts without
 *       choosing one refuses to start, with a sentence that names the
 *       setting. There is no default provider, and in particular there is no
 *       default mock.</li>
 *   <li><strong>AN UNKNOWN PROVIDER</strong> — a name that is neither
 *       {@code real} nor {@code mock} refuses to start as well.</li>
 *   <li><strong>THE MOCK OUTSIDE A SANDBOX</strong> — the mock is a sandbox
 *       tool: choosing it in a deployment that declares no sandbox profile
 *       refuses to start.</li>
 *   <li><strong>THE MOCK IN A SANDBOX</strong> — choosing it explicitly, with
 *       the sandbox profile or with the explicit setting, starts the
 *       application and registers the mock.</li>
 * </ol>
 *
 * <p>These are the tests that would have failed before the audit: with
 * {@code matchIfMissing = true} on the mock, a deployment that configured
 * nothing answered with a scripted sentence and looked healthy.
 */
class AiProviderSelectionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SandboxBackendApplication.class)
            .withPropertyValues(
                    "skillbridge.ai.enabled=true",
                    "skillbridge.sandbox.fixtures-dir=../fixtures");

    @Test
    @DisplayName("T-29: no provider at all — the application refuses to start and names the setting")
    void noProviderRefusesToStart() {
        runner.withPropertyValues("skillbridge.ai.provider=").run(context -> {
            assertThat(context).hasFailed();
            assertThat(messagesOf(context.getStartupFailure()))
                    .contains("SKILLBRIDGE_AI_PROVIDER");
        });
    }

    @Test
    @DisplayName("T-29: a provider that is not set at all — the application refuses to start")
    void anAbsentProviderRefusesToStart() {
        runner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(messagesOf(context.getStartupFailure()))
                    .contains("SKILLBRIDGE_AI_PROVIDER");
        });
    }

    @Test
    @DisplayName("T-29: an unknown provider — the application refuses to start and names the value")
    void anUnknownProviderRefusesToStart() {
        runner.withPropertyValues("skillbridge.ai.provider=openai").run(context -> {
            assertThat(context).hasFailed();
            assertThat(messagesOf(context.getStartupFailure()))
                    .contains("SKILLBRIDGE_AI_PROVIDER")
                    .contains("unknown")
                    .contains("openai");
        });
    }

    @Test
    @DisplayName("T-29: the mock outside a sandbox — the application refuses to start")
    void theMockOutsideASandboxRefusesToStart() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=mock",
                        "skillbridge.ai.mock.allow=false")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(messagesOf(context.getStartupFailure()))
                            .contains("mock provider is a sandbox tool");
                });
    }

    @Test
    @DisplayName("T-29: the mock with the explicit setting — the application starts and registers the mock")
    void theMockWithTheExplicitSettingStarts() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=mock",
                        "skillbridge.ai.mock.allow=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(AiProvider.class)).isInstanceOf(MockAiProvider.class);
                });
    }

    @Test
    @DisplayName("T-29: the mock with the sandbox profile — the application starts and registers the mock")
    void theMockWithTheSandboxProfileStarts() {
        runner.withPropertyValues("skillbridge.ai.provider=mock")
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("sandbox"))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(AiProvider.class)).isInstanceOf(MockAiProvider.class);
                });
    }

    @Test
    @DisplayName("T-29: the real provider — the mock is not registered next to it")
    void theRealProviderIsChosenAlone() {
        runner.withPropertyValues(
                        "skillbridge.ai.provider=real",
                        "skillbridge.ai.api-key=a-key-that-is-only-a-test",
                        "skillbridge.ai.base-url=https://example.invalid/v1")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeanNamesForType(MockAiProvider.class)).isEmpty();
                    assertThat(context.getBean(AiProvider.class))
                            .isInstanceOf(OpenAiCompatibleAiProvider.class);
                });
    }

    /**
     * The messages of a failure, from the outermost one to the innermost one.
     *
     * <p>The message of a failure is what a human reads, so it is the message
     * that is asserted — not the frames of a stack trace.
     *
     * @param failure the failure of the start-up
     * @return every message of the chain, joined
     */
    private static String messagesOf(Throwable failure) {
        StringBuilder text = new StringBuilder();
        Throwable current = failure;
        while (current != null) {
            text.append(current.getMessage()).append('\n');
            current = current.getCause();
        }
        return text.toString();
    }
}
