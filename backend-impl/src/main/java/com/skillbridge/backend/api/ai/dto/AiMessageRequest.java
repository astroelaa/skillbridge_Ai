package com.skillbridge.backend.api.ai.dto;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * THE REQUEST OF THE ASSISTANT — three fields, and nothing else.
 *
 * <p><strong>THERE IS NO {@code sessionId} HERE</strong><br>
 * The release is stateless: the conversation lives in the component state of
 * the client, not in a row of the server. A request that carries a
 * {@code sessionId} is answered exactly like a request that does not, and the
 * field is ignored: it is not a field of this record, so there is nowhere for
 * it to be stored.
 *
 * <p><strong>THE CONTEXT IS A REQUEST FOR A CATEGORY</strong><br>
 * The map holds the categories the member wants in the context. Every VALUE
 * inside it is ignored: the server resolves each category from the caller's
 * own rows, and a member identifier forged into a value never reaches the
 * provider. An unknown key is ignored as well.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiMessageRequest(String question, String topic, Map<String, Object> context) {
}
