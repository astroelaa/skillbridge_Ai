package com.skillbridge.backend.api.ai.dto;

import java.util.List;

/**
 * THE ANSWER OF THE ASSISTANT — six fields, and nothing else.
 *
 * <p><strong>THERE IS NO {@code sessionId} HERE</strong><br>
 * The answer carries no conversation identifier: the release is stateless and
 * the client keeps the conversation in its own state.
 *
 * <p><strong>THE FALLBACK</strong><br>
 * {@code fallbackUsed} says whether the answer came from the scripted
 * fallback instead of the model. The server never answers with the fallback —
 * the scripted matcher is the CLIENT's, and it is used when the server
 * refuses with AI005 or AI006 — so a server answer carries {@code false} and
 * a {@code null} model.
 */
public record AiMessageResponse(
        String answer,
        String topic,
        boolean fallbackUsed,
        String model,
        String requestId,
        List<String> sources) {
}
