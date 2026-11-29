package com.skillbridge.backend.api.ai;

import org.springframework.stereotype.Component;

/**
 * THE NO-OP MODERATION HOOK — a placeholder, and NOTHING MORE.
 *
 * <p><strong>THIS CLASS PROVIDES NO MODERATION AT ALL.</strong><br>
 * It does not filter, does not classify, does not refuse and does not look at
 * the content it is handed. Every call returns {@link Decision#ACCEPTED}
 * because the class has nothing to decide with.
 *
 * <p><strong>NOTHING IN THIS PROJECT IS MODERATED</strong><br>
 * The assistant of this sandbox is not moderated, and neither is the
 * assistant of the production project as it stands. Any statement to the
 * contrary — in a document, in a test name, in a conversation with the owner
 * — would be false. This class exists so that a moderation POLICY has a place
 * to land when the owner writes one, and so that the caller does not have to
 * be rewritten when it arrives.
 *
 * <p><strong>WHAT IT IS NOT</strong><br>
 * It is not a safety net, not a filter, not a classifier, and not a
 * guarantee of any kind. The provider's answer reaches the member because
 * nothing is standing in its way — and that is written down here, in one
 * sentence, so that nobody has to guess.
 */
@Component
public class NoOpModerationHook implements AiModerationHook {

    /**
     * Accepts everything.
     *
     * @param kind    what is being reviewed — ignored
     * @param content the text to review — ignored
     * @return {@link Decision#ACCEPTED}, always
     */
    @Override
    public Decision review(Kind kind, String content) {
        return Decision.ACCEPTED;
    }
}
