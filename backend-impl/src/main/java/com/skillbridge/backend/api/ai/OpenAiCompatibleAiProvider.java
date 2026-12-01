package com.skillbridge.backend.api.ai;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

import com.skillbridge.backend.api.ai.AiProvider.ContextBlock;
import com.skillbridge.backend.api.ai.AiProvider.ProviderAnswer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

/**
 * THE OPENAI-COMPATIBLE ADAPTER — a generic HTTP adapter, and NOT a provider
 * decision.
 *
 * <p><strong>WHAT IT IS</strong><br>
 * It speaks a widely used HTTP shape: a chat completion, a JSON body, an
 * answer under {@code choices[0].message.content}. It is here so that the
 * assistant can be tried against a real endpoint.
 *
 * <p><strong>WHAT IT IS NOT</strong><br>
 * It does not decide WHICH provider the project uses: that is an owner
 * decision. If the owner picks a provider with another shape, THIS CLASS IS
 * REPLACED by one new class implementing {@link AiProvider}, and nothing else
 * changes — not the controller, not the service, not the context builder.
 *
 * <p><strong>THE KEY</strong><br>
 * The key is read from the environment and put in an {@code Authorization}
 * header. It never reaches a log line, never reaches a response body and
 * never reaches an exception message: the failures of the provider are
 * turned into a fixed sentence before they are thrown.
 *
 * <p><strong>THE LIMITS</strong><br>
 * A connect timeout and a read timeout are applied. A body larger than
 * {@code skillbridge.ai.max-response-bytes} is refused — the announced
 * length is checked first and the stream is stopped as soon as it has
 * produced more than the limit — and the answer is cut to
 * {@code skillbridge.ai.max-answer-chars}.
 *
 * <p><strong>IT IS CHOSEN, NEVER DEFAULTED</strong><br>
 * The bean exists only when the deployment has chosen it explicitly
 * ({@code skillbridge.ai.provider=real}); there is no {@code matchIfMissing}
 * here. The mock provider is not registered next to it, so a failure of this
 * adapter is a failure of the request — AI005 — and never a scripted answer.
 */
@Component
@ConditionalOnProperty(prefix = "skillbridge.ai", name = "provider", havingValue = "real")
public class OpenAiCompatibleAiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleAiProvider.class);

    /** The path of the chat completion, appended to the configured base url. */
    private static final String COMPLETIONS_PATH = "/chat/completions";

    private final RestClient restClient;
    private final AiProviderProperties properties;
    private final AiProviderPayload payload;
    private final ObjectMapper mapper;

    /**
     * @param properties the settings of the assistant
     * @param payload    the builder of the outbound payload
     * @param mapper     the JSON reader of the project
     */
    public OpenAiCompatibleAiProvider(AiProviderProperties properties, AiProviderPayload payload,
                                      ObjectMapper mapper) {
        this.properties = properties;
        this.payload = payload;
        this.mapper = mapper;
        // The key is checked first: a deployment that is missing the key must
        // be told about the key, whatever else is missing too.
        requireApiKey(properties);
        this.restClient = RestClient.builder()
                .baseUrl(requireBaseUrl(properties))
                .requestFactory(requestFactory(properties))
                .build();
    }

    /**
     * The request factory, with the two timeouts of the contract.
     */
    private static JdkClientHttpRequestFactory requestFactory(AiProviderProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(1, properties.getConnectTimeoutMs())))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(Math.max(1, properties.getServiceTimeoutMs())));
        return factory;
    }

    /**
     * The base url of the provider.
     *
     * <p>A missing base url is a MISCONFIGURATION, and a misconfiguration
     * never falls back to the mock provider: the application refuses to start
     * with a message that names the setting.
     */
    private static String requireBaseUrl(AiProviderProperties properties) {
        String baseUrl = properties.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException(
                    "SKILLBRIDGE_AI_BASE_URL is not set: the assistant cannot reach a provider without it");
        }
        return baseUrl.trim();
    }

    /**
     * The api key of the provider.
     *
     * <p>A missing key is a MISCONFIGURATION, and a misconfiguration never
     * falls back to the mock provider: the application refuses to start with
     * a message that names the setting.
     */
    private static void requireApiKey(AiProviderProperties properties) {
        String apiKey = properties.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "SKILLBRIDGE_AI_API_KEY is not set: the assistant cannot reach a provider without it");
        }
    }

    @Override
    public String name() {
        return "openai-compatible";
    }

    @Override
    public ProviderAnswer ask(String requestId, String systemPrompt, String userPrompt, List<ContextBlock> context) {
        long startedAt = System.nanoTime();
        String body = payload.toJson(properties.getModel(), systemPrompt, userPrompt, context);
        try {
            String raw = restClient.post()
                    .uri(COMPLETIONS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getApiKey())
                    .body(body)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().isError()) {
                            throw AiProviderFailure.failed("the provider answered with an error status");
                        }
                        Long announced = announcedLength(response.getHeaders());
                        if (announced != null && announced > properties.getMaxResponseBytes()) {
                            throw AiProviderFailure.failed("the provider response is larger than the limit");
                        }
                        try (InputStream stream = response.getBody()) {
                            return AiProviderResponses.readBounded(stream, properties.getMaxResponseBytes());
                        }
                    }, false);

            String answer = AiProviderResponses.extractAnswer(raw, properties.getMaxResponseBytes(), mapper);
            return new ProviderAnswer(AiProviderResponses.truncate(answer, properties.getMaxAnswerChars()),
                    properties.getModel(), false);
        } catch (AiProviderFailure e) {
            log.warn("provider={} model={} outcome=failed latencyMs={} requestId={}",
                    name(), properties.getModel(), (System.nanoTime() - startedAt) / 1_000_000L, MDC.get("requestId"));
            throw e;
        } catch (Exception e) {
            // The class of the failure is enough to find it. The message of a
            // failure of the client may hold the url of the provider, and the
            // url of the provider is a secret of the deployment.
            log.warn("provider={} model={} outcome=failed type={} latencyMs={} requestId={}",
                    name(), properties.getModel(), e.getClass().getName(),
                    (System.nanoTime() - startedAt) / 1_000_000L, MDC.get("requestId"));
            throw AiProviderFailure.failed("the provider could not be reached");
        }
    }

    /**
     * The length the response announces, when it announces one.
     */
    private static Long announcedLength(HttpHeaders headers) {
        String value = headers.getFirst(HttpHeaders.CONTENT_LENGTH);
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
