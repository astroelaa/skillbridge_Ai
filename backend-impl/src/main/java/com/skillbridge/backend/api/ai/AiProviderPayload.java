package com.skillbridge.backend.api.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.skillbridge.backend.api.ai.AiProvider.ContextBlock;

import tools.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

/**
 * THE OUTBOUND PAYLOAD — the body that goes to the provider.
 *
 * <p><strong>ONE BUILDER FOR BOTH PROVIDERS</strong><br>
 * The mock provider and the OpenAI-compatible adapter build the very same
 * body, so the privacy test can assert on the payload of the mock and know
 * that it is the payload the real adapter would have sent.
 *
 * <p><strong>WHAT IS IN IT</strong><br>
 * The model, the system prompt, the member's question, and one message per
 * category of the member's own data. The categories are already reduced to
 * the allowed fields by {@link AiContextBuilder} — this class does not decide
 * what may travel, it only puts the parts where they belong.
 *
 * <p><strong>WHAT IS NOT IN IT, EVER</strong><br>
 * No profile, no e-mail, no name, no bio, no country, no gender, no date of
 * birth, no identifier of another member, no free text of a request, no note
 * of a session, no ledger row, no dispute, no token and no key.
 */
@Component
public final class AiProviderPayload {

    private final ObjectMapper mapper;

    /**
     * @param mapper the JSON writer of the project
     */
    public AiProviderPayload(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * Builds the body of the provider call.
     *
     * @param model        the model identifier
     * @param systemPrompt the system prompt
     * @param userPrompt   the member's own question
     * @param context      the categories of the member's own data
     * @return the JSON text of the body
     */
    public String toJson(String model, String systemPrompt, String userPrompt, List<ContextBlock> context) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model == null ? "" : model);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(message("system", systemPrompt));
        messages.add(message("user", userPrompt));
        if (context != null) {
            for (ContextBlock block : context) {
                messages.add(message("system", "CONTEXT " + block.category() + ":\n" + block.content()));
            }
        }
        body.put("messages", messages);
        return mapper.writeValueAsString(body);
    }

    private static Map<String, String> message(String role, String content) {
        Map<String, String> message = new LinkedHashMap<>();
        message.put("role", role);
        message.put("content", content == null ? "" : content);
        return message;
    }
}
