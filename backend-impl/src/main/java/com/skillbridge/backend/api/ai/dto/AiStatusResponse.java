package com.skillbridge.backend.api.ai.dto;

/**
 * THE STATE OF THE ASSISTANT — what the interface shows before the member
 * asks anything.
 *
 * <p><strong>WHAT THIS CARRIES</strong><br>
 * Whether the assistant is available in this deployment, which model is
 * configured, how many calls the caller has left in this hour, and whether a
 * scripted fallback can answer when the model cannot.
 *
 * <p><strong>WHAT THIS NEVER CARRIES</strong><br>
 * The api key (not even a prefix or a suffix of it), the base url of the
 * provider, the account of the provider, and any member data. The route
 * answers with these four fields and with nothing else.
 *
 * @param enabled           whether the assistant is available here
 * @param model             the configured model, or null when none is configured
 * @param remainingThisHour how many calls the caller has left in this hour
 * @param fallbackAvailable whether a scripted fallback can answer instead
 */
public record AiStatusResponse(
        boolean enabled,
        String model,
        long remainingThisHour,
        boolean fallbackAvailable) {
}
