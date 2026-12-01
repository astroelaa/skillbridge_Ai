package com.skillbridge.backend.api.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.skillbridge.backend.api.ai.AiProvider.ContextBlock;
import com.skillbridge.backend.api.ai.AiProvider.ProviderAnswer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * THE MOCK PROVIDER — deterministic, scriptable, and it keeps every payload
 * it was asked to send.
 *
 * <p><strong>IT IS A SANDBOX AND TEST TOOL</strong><br>
 * It answers without a network, without a key and without a bill, and it is
 * not a provider: it is the double of one.
 *
 * <p><strong>IT IS NEVER A DEFAULT</strong><br>
 * The bean exists only when the deployment has CHOSEN it explicitly
 * ({@code skillbridge.ai.provider=mock}) — there is no {@code matchIfMissing}
 * here, so a deployment that says nothing gets no provider at all and refuses
 * to start. On top of that, {@link AiProviderGuard} refuses this provider
 * outside a sandbox, a test or a demo: a production deployment that asks for
 * the mock fails the start-up instead of answering with a scripted sentence.
 *
 * <p><strong>IT RECORDS EVERY OUTBOUND PAYLOAD</strong><br>
 * Every call keeps the body it would have sent. That is what makes the
 * privacy boundary testable: the assertion is made on the payload that
 * actually left the server, not on a reading of the code.
 *
 * <p><strong>THE OUTCOMES</strong><br>
 * The outcome is chosen with {@code skillbridge.ai.mock.outcome}:
 * <ul>
 *   <li>{@code ok} — the normal answer;</li>
 *   <li>{@code timeout} — the provider did not answer in time;</li>
 *   <li>{@code error} — the provider failed;</li>
 *   <li>{@code refusal} — the provider refused to answer;</li>
 *   <li>{@code unsafe} — the provider answered with content the product does
 *       not pass on;</li>
 *   <li>{@code oversized} — the provider answered with a body larger than
 *       {@code skillbridge.ai.max-response-bytes}.</li>
 * </ul>
 *
 * <p><strong>WHAT IT LOGS</strong><br>
 * The name of the provider, the model, the outcome, the latency and the
 * request identifier. Never the payload, never the question, never the
 * context, never the answer and never a key.
 */
@Component
@ConditionalOnProperty(prefix = "skillbridge.ai", name = "provider", havingValue = "mock", matchIfMissing = false)
public class MockAiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(MockAiProvider.class);

    /** The name the local double answers under, when no model is configured. */
    static final String MODEL_NAME = "sandbox-mock";

    /** The answer of the {@code ok} outcome. */
    static final String SCRIPTED_ANSWER =
            "This is the sandbox assistant. It answers from the context of the account it is given, "
                    + "and it is the local double of a provider — no network and no key were used.";

    private final AiProviderProperties properties;
    private final AiProviderPayload payload;
    private final ObjectMapper mapper;
    private final String outcome;
    private final List<CapturedRequest> captured = new CopyOnWriteArrayList<>();

    /**
     * @param properties the settings of the assistant
     * @param payload    the builder of the outbound payload
     * @param mapper     the JSON writer of the project
     * @param outcome    the scripted outcome of this provider
     */
    public MockAiProvider(AiProviderProperties properties, AiProviderPayload payload,
                          ObjectMapper mapper,
                          @Value("${skillbridge.ai.mock.outcome:ok}") String outcome) {
        this.properties = properties;
        this.payload = payload;
        this.mapper = mapper;
        this.outcome = outcome == null || outcome.isBlank() ? "ok" : outcome.trim().toLowerCase();
    }

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public ProviderAnswer ask(String requestId, String systemPrompt, String userPrompt, List<ContextBlock> context) {
        long startedAt = System.nanoTime();
        String body = payload.toJson(model(), systemPrompt, userPrompt, context);
        captured.add(new CapturedRequest(body, systemPrompt, userPrompt,
                context == null ? List.of() : new ArrayList<>(context)));

        try {
            switch (outcome) {
                case "timeout" -> throw AiProviderFailure.failed("the provider did not answer in time");
                case "error" -> throw AiProviderFailure.failed("the provider failed");
                case "refusal" -> throw AiProviderFailure.refused("the provider refused to answer");
                case "unsafe" -> throw AiProviderFailure.refused("the provider answered with content that is not passed on");
                case "oversized" -> {
                    // A body that is larger than the limit. It goes through the
                    // very same reading as every other body, and the reading is
                    // what refuses it: the body is not parsed and not answered.
                    String huge = "x".repeat(Math.max(1, properties.getMaxResponseBytes()) + 1024);
                    AiProviderResponses.extractAnswer(bodyOf(huge), properties.getMaxResponseBytes(), mapper);
                    throw AiProviderFailure.failed("the provider response is larger than the limit");
                }
                default -> {
                    // The normal answer.
                }
            }
            String answer = AiProviderResponses.extractAnswer(
                    bodyOf(SCRIPTED_ANSWER), properties.getMaxResponseBytes(), mapper);
            return new ProviderAnswer(AiProviderResponses.truncate(answer, properties.getMaxAnswerChars()),
                    model(), false);
        } finally {
            log.info("provider={} model={} outcome={} latencyMs={} requestId={}",
                    name(), model(), outcome, (System.nanoTime() - startedAt) / 1_000_000L,
                    MDC.get("requestId"));
        }
    }

    /**
     * The identifier of the model that answered.
     *
     * <p>The local double has no model of its own, so it names itself: an answer that
     * came from the sandbox says so, and a reader is never left with an empty field
     * that could mean anything. A deployment that configures a model uses its name.
     */
    private String model() {
        String configured = properties.getModel();
        return configured == null || configured.isBlank() ? MODEL_NAME : configured;
    }

    /**
     * The body a provider of this shape would answer with.
     */
    private String bodyOf(String answer) {
        return mapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of(
                        "message", Map.of("role", "assistant", "content", answer)))));
    }

    /**
     * The payloads this provider was asked to send.
     *
     * @return the captured requests, oldest first
     */
    public List<CapturedRequest> captured() {
        return List.copyOf(captured);
    }

    /**
     * The last payload this provider was asked to send.
     *
     * @return the captured request
     */
    public CapturedRequest lastCaptured() {
        if (captured.isEmpty()) {
            throw new IllegalStateException("the mock provider was never called");
        }
        return captured.get(captured.size() - 1);
    }

    /**
     * Forgets the captured payloads.
     */
    public void reset() {
        captured.clear();
    }

    /**
     * ONE OUTBOUND REQUEST, AS IT WAS GOING TO BE SENT.
     *
     * @param payload      the body of the request
     * @param systemPrompt the system prompt
     * @param userPrompt   the question of the member
     * @param context      the categories of the member's own data
     */
    public record CapturedRequest(String payload, String systemPrompt, String userPrompt,
                                   List<ContextBlock> context) {
    }
}
