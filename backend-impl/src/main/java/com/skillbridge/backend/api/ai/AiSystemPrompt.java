package com.skillbridge.backend.api.ai;

/**
 * THE SYSTEM PROMPT — the one constant that tells the model what it is.
 *
 * <p><strong>WHY IT IS A CONSTANT IN THE REPOSITORY</strong><br>
 * The prompt is a decision, and a decision that only exists in the memory of
 * whoever typed it is a decision nobody can review. It lives here, next to the
 * code that sends it, and a test holds it in place.
 *
 * <p><strong>WHAT IT MAY NOT DO</strong><br>
 * It may not name a member, it may not name a field of a member, and it may
 * not ask for anything. It says three things: answer from the context that
 * was given, say when the context is not enough, and do not invent facts.
 *
 * <p><strong>IT CARRIES NO SECRET</strong><br>
 * There is no key, no url and no member data in it, and it is never logged.
 */
public final class AiSystemPrompt {

    /**
     * The system prompt of the assistant.
     *
     * <p>The context of the caller is given to the model in SEPARATE messages,
     * one per category, and never inside this prompt: the prompt is the same
     * for every caller, and a prompt that carried a caller's data would be a
     * prompt that had to be built per request — and a prompt that is logged,
     * cached or compared would then carry that data with it.
     */
    public static final String TEXT = """
            You are the SkillBridge assistant. You help a member of a peer-to-peer \
            skill exchange with what is in their own account.

            Rules:
            - Answer only from the CONTEXT messages you are given. They hold the \
            member's own rows, reduced to the fields the product allows.
            - If the context does not hold the answer, say plainly that the \
            information is not in the context and suggest what the member could \
            ask next. Never guess, never complete a table from your own knowledge, \
            and never present a general fact as something from the member's account.
            - Keep the answer short and practical.
            - Do not repeat the context back verbatim, and do not mention that a \
            context exists.
            - If the question asks for something outside the product, say that the \
            assistant only answers questions about the member's own account.
            """;

    private AiSystemPrompt() {
    }
}
