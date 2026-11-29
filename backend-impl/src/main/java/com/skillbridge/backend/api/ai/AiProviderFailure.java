package com.skillbridge.backend.api.ai;

/**
 * THE FAILURE OF A PROVIDER — the one thing a provider may throw.
 *
 * <p><strong>WHY IT IS NOT AN {@link com.skillbridge.backend.api.ApiException}</strong><br>
 * The AI codes are what the client sees. The failure of a provider is not a
 * code of its own: it becomes AI005, and the caller of the provider decides
 * that. Keeping the two apart means a provider can never invent an HTTP
 * status and can never leak a code of the shared guard into the client.
 *
 * <p><strong>WHAT THE MESSAGE MAY HOLD</strong><br>
 * A fixed sentence. Never the api key, never a part of it, never an
 * {@code Authorization} header, never a body of the provider and never a
 * statement of a database. The reason of a failure is written down here, and
 * the caller logs the class of the failure and nothing more.
 */
public class AiProviderFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final boolean refusal;

    protected AiProviderFailure(String message, boolean refusal) {
        super(message);
        this.refusal = refusal;
    }

    /**
     * A provider that failed, timed out, or answered with something unreadable.
     *
     * @param message a fixed sentence
     * @return the failure
     */
    public static AiProviderFailure failed(String message) {
        return new AiProviderFailure(message, false);
    }

    /**
     * A provider that refused to answer, or that answered with content the
     * product does not pass on.
     *
     * @param message a fixed sentence
     * @return the refusal
     */
    public static AiProviderFailure refused(String message) {
        return new AiProviderFailure(message, true);
    }

    /**
     * Whether this failure is a refusal of the provider itself.
     *
     * @return true when the provider refused
     */
    public boolean isRefusal() {
        return refusal;
    }
}
