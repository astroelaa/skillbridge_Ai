package com.skillbridge.backend.api.ai;

import java.util.List;

/**
 * THE PROVIDER SEAM — one interface, so that a provider is one class and
 * nothing else.
 *
 * <p><strong>WHAT THIS IS NOT</strong><br>
 * This interface does not decide WHICH provider is used. That is an owner
 * decision. What is decided here is the shape of the seam: whatever is behind
 * it, the assistant asks a question and gets an answer, and everything else
 * — the context, the quota, the errors, the logging — is the same.
 *
 * <p><strong>THE TWO IMPLEMENTATIONS</strong><br>
 * <ul>
 *   <li>{@link MockAiProvider} — deterministic, scriptable, records every
 *       outbound payload. Sandbox and test only.</li>
 *   <li>{@link OpenAiCompatibleAiProvider} — a generic adapter that speaks a
 *       widely used HTTP shape. If the owner picks a provider with another
 *       shape, this class is REPLACED by one new class implementing
 *       {@code AiProvider}, and nothing else changes.</li>
 * </ul>
 *
 * <p><strong>THE SERVER IS THE ONLY ONE WHO SPEAKS TO THE PROVIDER</strong><br>
 * The browser only ever calls {@code /api/ai/messages}. The key, the base url
 * and the model live on the server and travel to the provider and to nothing
 * else.
 */
public interface AiProvider {

    /**
     * Asks the provider.
     *
     * @param systemPrompt the system prompt, the same for every caller
     * @param userPrompt   the member's own question
     * @param context      the member's own rows, reduced to the allowed fields,
     *                     one block per category; empty when the member asked
     *                     for no context at all
     * @return the answer of the provider
     * @throws AiProviderFailure when the provider failed, timed out, refused,
     *                             or answered with something that could not be
     *                             read — the caller turns it into AI005
     */
    ProviderAnswer ask(String requestId, String systemPrompt, String userPrompt, List<ContextBlock> context);

    /**
     * The name of this provider, for the logs and for the status route.
     *
     * @return the name
     */
    default String name() {
        return getClass().getSimpleName();
    }

    /**
     * ONE CATEGORY OF THE CALLER'S OWN DATA.
     *
     * @param category one of {@code skills}, {@code requests}, {@code sessions},
     *                 {@code wallet}
     * @param content  the rows of that category, already reduced to the
     *                 allowed fields, as a JSON text
     */
    record ContextBlock(String category, String content) {
    }

    /**
     * THE ANSWER OF A PROVIDER.
     *
     * @param answer       the text to render
     * @param model        the identifier of the model that answered
     * @param fallbackUsed always false here: a provider never answers with the
     *                     scripted fallback — the fallback is the CLIENT's
     */
    record ProviderAnswer(String answer, String model, boolean fallbackUsed) {
    }
}
