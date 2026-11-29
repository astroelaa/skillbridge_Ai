package com.skillbridge.backend.api.ai;

import java.util.List;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * THE CHOICE OF THE PROVIDER — checked before a single bean is built.
 *
 * <p><strong>WHY THIS IS A SEPARATE CLASS</strong><br>
 * A provider is chosen by ONE setting, and a mistake in that setting must be
 * visible at the very start of the application — not in the middle of the
 * first call, and never as a silent change of behaviour. This class therefore
 * runs as a {@link BeanFactoryPostProcessor}: it is called while the context
 * is still being prepared, before the beans of the AI package exist, so a
 * wrong setting fails the start-up with a sentence that names the setting.
 *
 * <p><strong>THE FOUR RULES</strong><br>
 * <ol>
 *   <li><strong>THE PROVIDER IS CHOSED, NEVER DEFAULTED.</strong> There is no
 *       default provider. A deployment that starts without choosing one
 *       REFUSES TO START. The question "which provider is this?" always has
 *       an answer that somebody wrote down.</li>
 *   <li><strong>THE MOCK IS A SANDBOX TOOL.</strong> The local double may be
 *       chosen only in a deployment that declares itself a sandbox, a test or
 *       a demo — through the profile {@code sandbox}, {@code test} or
 *       {@code demo}, or through the explicit setting
 *       {@code skillbridge.ai.mock.allow=true}. Anywhere else, choosing the
 *       mock fails the start-up.</li>
 *   <li><strong>THE REAL PROVIDER IS EXPLICIT.</strong> {@code real} names the
 *       OpenAI-compatible adapter, which refuses to be built without a key
 *       and a base url.</li>
 *   <li><strong>THERE IS NO FALLBACK, EVER.</strong> Nothing here chooses a
 *       provider on behalf of another one: a provider that fails is a failure
 *       of the request (AI005), and it is never answered from the mock.</li>
 * </ol>
 *
 * <p><strong>WHAT IT NEVER DOES</strong><br>
 * It never reads a key, it never logs anything, and it never decides which
 * provider a deployment SHOULD use. It only refuses the configurations that
 * would make a deployment lie about itself.
 *
 * <p><strong>WHY IT TAKES NO CONSTRUCTOR ARGUMENT</strong><br>
 * A post-processor of the bean factory is created before the machinery that
 * resolves the arguments of a constructor exists, so it takes nothing and
 * reads the environment out of the factory it is given.
 */
@Component
public class AiProviderGuard implements BeanFactoryPostProcessor {

    /** The setting that chooses the provider. */
    public static final String PROVIDER_PROPERTY = "skillbridge.ai.provider";

    /** The setting that allows the mock provider outside a sandbox profile. */
    public static final String MOCK_ALLOW_PROPERTY = "skillbridge.ai.mock.allow";

    /** The name of the local double of a provider. */
    public static final String MOCK = "mock";

    /** The name of the real provider, reached from the server only. */
    public static final String REAL = "real";

    public static final String FASTAPI = "fastapi";

    /** The profiles in which the mock provider may be used. */
    private static final List<String> SANDBOX_PROFILES = List.of("sandbox", "test", "demo");

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        Environment environment = environmentOf(beanFactory);

        String configured = environment.getProperty(PROVIDER_PROPERTY);
        String provider = configured == null ? "" : configured.trim().toLowerCase();

        /* Rule 1: the provider is chosen, never defaulted. */
        if (provider.isEmpty()) {
            throw new IllegalStateException(
                    "SKILLBRIDGE_AI_PROVIDER is not set: choose 'real' for a provider that is reached from "
                            + "the server, or 'mock' for the local double of one — and the mock is a sandbox "
                            + "tool that a production deployment may not use");
        }

        /* Rule 3: the real provider is explicit. */
        if (!MOCK.equals(provider) && !REAL.equals(provider) && !FASTAPI.equals(provider)) {
            throw new IllegalStateException(
                    "SKILLBRIDGE_AI_PROVIDER is unknown ('" + configured + "'): valid names are 'real', "
                            + "'fastapi', and 'mock'");
        }

        /* Rule 2: the mock is a sandbox tool. */
        if (MOCK.equals(provider) && !mockAllowed(environment)) {
            throw new IllegalStateException(
                    "the mock provider is a sandbox tool and this deployment is not a sandbox: start it with "
                            + "the profile 'sandbox', or set SKILLBRIDGE_AI_MOCK_ALLOW=true in a test or a "
                            + "demo. The mock provider must never answer in a production deployment");
        }
    }

    /**
     * The environment of this deployment.
     *
     * @param beanFactory the factory of this context
     * @return the environment
     */
    private static Environment environmentOf(ConfigurableListableBeanFactory beanFactory) {
        return beanFactory.getBean(Environment.class);
    }

    /**
     * Whether this deployment may use the local double.
     *
     * @param environment the environment of this deployment
     * @return true when the profile says sandbox/test/demo, or when the
     *         setting allows it explicitly
     */
    private static boolean mockAllowed(Environment environment) {
        if (environment.getProperty(MOCK_ALLOW_PROPERTY, Boolean.class, Boolean.FALSE)) {
            return true;
        }
        return environment.acceptsProfiles(Profiles.of(SANDBOX_PROFILES.toArray(new String[0])));
    }
}
