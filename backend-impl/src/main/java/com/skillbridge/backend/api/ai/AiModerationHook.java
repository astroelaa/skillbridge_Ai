package com.skillbridge.backend.api.ai;

/**
 * THE MODERATION SEAM — one interface, so that a policy can be added later
 * without touching the caller.
 *
 * <p><strong>WHAT THE DEFAULT IMPLEMENTATION DOES</strong><br>
 * Nothing. {@link NoOpModerationHook} accepts everything, filters nothing,
 * classifies nothing and refuses nothing. It is a PLACEHOLDER, not a filter,
 * and nothing that this project ships may be described as moderated.
 *
 * <p><strong>WHY THE SEAM EXISTS AT ALL</strong><br>
 * So that the day the owner decides what the assistant may answer, the
 * decision has exactly one place to live: here. The caller already consults
 * this hook, so a policy drops in without a change to the service, to the
 * controller or to the provider.
 *
 * <p><strong>WHAT MAY BE REVIEWED</strong><br>
 * The question of the member (before the provider is called), the answer of
 * the provider (after it answered), and a refusal of the provider itself.
 * A refusal is reviewed so that a policy can observe it; a refusal is still
 * a refusal, and the hook's decision cannot turn it into an answer.
 */
public interface AiModerationHook {

    /**
     * What is being reviewed.
     */
    enum Kind {
        /** The question of the member, before the provider is called. */
        QUESTION,
        /** The answer of the provider, before it is returned to the member. */
        ANSWER,
        /** A refusal of the provider itself. */
        PROVIDER_REFUSAL
    }

    /**
     * The decision of the hook.
     */
    enum Decision {
        /** The content may be used. */
        ACCEPTED,
        /** The content may not be used. */
        REFUSED
    }

    /**
     * Reviews one piece of content.
     *
     * @param kind    what is being reviewed
     * @param content the text to review
     * @return the decision of the hook
     */
    Decision review(Kind kind, String content);
}
