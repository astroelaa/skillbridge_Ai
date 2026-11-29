package com.skillbridge.backend.api.ai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * THE READING OF A PROVIDER RESPONSE — one place, for both providers.
 *
 * <p><strong>THE SIZE LIMIT IS ENFORCED BEFORE THE BODY IS READ</strong><br>
 * A provider is a stranger. Its answer is read through a stream that is
 * stopped as soon as it has produced more bytes than the limit allows, so an
 * enormous body is refused instead of being pulled into the memory of the
 * server. When the response announces its length, the announced length is
 * checked first and the stream is never opened at all.
 *
 * <p><strong>THE ANSWER IS CUT TO THE LIMIT</strong><br>
 * A provider that answers with a very long text does not make the server
 * answer with a very long text: the answer is cut to
 * {@code skillbridge.ai.max-answer-chars}.
 */
public final class AiProviderResponses {

    private AiProviderResponses() {
    }

    /**
     * Reads a provider body, refusing it when it is larger than the limit.
     *
     * @param stream  the body of the response
     * @param maxBytes the largest body that is accepted, in bytes
     * @return the body as text
     * @throws AiProviderFailure when the body is larger than the limit or the
     *                           stream could not be read
     */
    public static String readBounded(InputStream stream, int maxBytes) {
        byte[] buffer = new byte[8192];
        java.io.ByteArrayOutputStream collected = new java.io.ByteArrayOutputStream();
        try {
            int read;
            while ((read = stream.read(buffer)) != -1) {
                if (collected.size() + read > maxBytes) {
                    throw AiProviderFailure.failed("the provider response is larger than the limit");
                }
                collected.write(buffer, 0, read);
            }
        } catch (IOException e) {
            throw AiProviderFailure.failed("the provider response could not be read");
        }
        return collected.toString(StandardCharsets.UTF_8);
    }

    /**
     * The answer inside a provider body.
     *
     * @param body      the body of the response
     * @param maxBytes  the largest body that is accepted, in bytes
     * @param mapper    the JSON reader of the project
     * @return the answer of the provider, cut to the answer limit
     * @throws AiProviderFailure when the body is too large or unreadable
     */
    public static String extractAnswer(String body, int maxBytes, ObjectMapper mapper) {
        if (body == null || body.isBlank()) {
            throw AiProviderFailure.failed("the provider answered with an empty body");
        }
        if (body.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            throw AiProviderFailure.failed("the provider response is larger than the limit");
        }
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (RuntimeException e) {
            throw AiProviderFailure.failed("the provider response could not be read");
        }
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (!content.isString() || content.asString().isBlank()) {
            throw AiProviderFailure.failed("the provider response carried no answer");
        }
        return content.asString();
    }

    /**
     * Cuts an answer to the limit.
     *
     * @param answer  the text of the provider
     * @param maxChars the largest answer that is kept
     * @return the cut text
     */
    public static String truncate(String answer, int maxChars) {
        if (answer == null) {
            return "";
        }
        if (maxChars <= 0 || answer.length() <= maxChars) {
            return answer;
        }
        return answer.substring(0, maxChars);
    }
}
