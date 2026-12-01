package com.skillbridge.backend.api.ai;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import com.skillbridge.backend.api.ApiException;
import com.skillbridge.backend.api.ai.AiModerationHook.Kind;
import com.skillbridge.backend.api.ai.AiProvider.ContextBlock;
import com.skillbridge.backend.api.ai.AiProvider.ProviderAnswer;
import com.skillbridge.backend.api.ai.dto.AiMessageRequest;
import com.skillbridge.backend.api.ai.dto.AiMessageResponse;
import com.skillbridge.backend.api.ai.dto.AiStatusResponse;
import com.skillbridge.backend.api.auth.BearerTokens;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * THE ASSISTANT — the order of the checks, the quota, the context and the
 * provider call.
 *
 * <p><strong>THE ORDER OF THE CHECKS IS THE CONTRACT'S</strong><br>
 * <ol>
 *   <li>the body is readable and the question is well formed → AI001;</li>
 *   <li>the bearer token is present and well formed → AI002;</li>
 *   <li>the token resolves to a caller and the account is active → AI002 / AI003;</li>
 *   <li>the assistant is enabled in this deployment → AI006;</li>
 *   <li>the caller is inside the hourly quota → AI004;</li>
 *   <li>the provider is called → 200, or AI005.</li>
 * </ol>
 * Anything else is AI007. The order matters: a caller who is over the quota
 * must not cost a provider call, and a deployment with the assistant switched
 * off must not answer anybody.
 *
 * <p><strong>THE ACCOUNT RULE STAYS IN THE DATABASE</strong><br>
 * The data access layer refuses a suspended account with SQLSTATE
 * {@code SB062} and a token it cannot resolve with {@code SB079} and its
 * neighbours. This class walks the chain of causes, reads the SQLSTATE and
 * TRANSLATES it: SB062 becomes AI003, the token states become AI002, and
 * every other SQLSTATE is re-thrown untouched so that the shared handler
 * maps it exactly as it always does. The rule is never re-derived here.
 *
 * <p><strong>THE FALLBACK IS THE CLIENT'S</strong><br>
 * The server never answers with the scripted fallback. When the provider
 * fails, the server refuses with AI005 and the client falls back to its own
 * matcher and labels the answer as a fallback. That is why
 * {@code fallbackUsed} is always false in a server answer.
 *
 * <p><strong>WHAT IS LOGGED</strong><br>
 * The request identifier, the outcome, the provider, the model, the latency
 * and the SIZE of the question and of the context. Never the question, never
 * the topic, never the prompt, never the context, never the answer, never a
 * token and never a key.
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    /** The token states of the database: a token the caller cannot use. */
    private static final List<String> TOKEN_STATES = List.of(
            "SB079", "SB080", "SB081", "SB082", "SB083",
            "SB084", "SB085", "SB086", "SB087", "SB088");

    /** The state of the database for an account that is not active. */
    private static final String STATE_ACCOUNT_NOT_ACTIVE = "SB062";

    private final AiProvider provider;
    private final AiContextBuilder contextBuilder;
    private final AiQuotaService quota;
    private final AiModerationHook moderation;
    private final AiProviderProperties properties;

    /**
     * @param provider       the provider of this deployment
     * @param contextBuilder the builder of the context of the caller
     * @param quota          the hourly quota
     * @param moderation     the moderation seam
     * @param properties     the settings of the assistant
     */
    public AiService(AiProvider provider, AiContextBuilder contextBuilder, AiQuotaService quota,
                     AiModerationHook moderation, AiProviderProperties properties) {
        this.provider = provider;
        this.contextBuilder = contextBuilder;
        this.quota = quota;
        this.moderation = moderation;
        this.properties = properties;
    }

    /**
     * Asks the assistant.
     *
     * @param authorization the raw {@code Authorization} header
     * @param request       the body of the request; may be absent
     * @return the answer of the assistant
     */
    public AiMessageResponse ask(String authorization, AiMessageRequest request) {
        String requestId = UUID.randomUUID().toString();
        long startedAt = System.nanoTime();
        try {
            // 1. the body is readable and the question is well formed
            String question = question(request);
            String topic = topic(request);

            // 2. the bearer token is present and well formed
            String token = token(authorization);

            // 3. the token resolves to a caller and the account is active
            contextBuilder.resolveCaller(token);

            // 4. the assistant is enabled in this deployment
            if (!properties.isEnabled()) {
                throw AiErrors.ai006();
            }

            // 5. the caller is inside the hourly quota
            AiQuotaService.Quota decision = quota.consume(token);
            if (!decision.allowed()) {
                throw AiErrors.ai004();
            }

            // 6. the provider is called
            List<ContextBlock> context = contextBuilder.build(token, request == null ? null : request.context());
            String userPrompt = userPrompt(question, topic);
            ProviderAnswer answer = askProvider(requestId, userPrompt, context);

            if (moderation.review(Kind.ANSWER, answer.answer()) == AiModerationHook.Decision.REFUSED) {
                log.warn("ai request requestId={} outcome=AI005 reason=moderation latencyMs={}",
                        requestId, latency(startedAt));
                throw AiErrors.ai005();
            }

            log.info("ai request requestId={} outcome=ok provider={} model={} latencyMs={} questionChars={} contextChars={}",
                    requestId, provider.name(), answer.model(), latency(startedAt),
                    question.length(), contextChars(context));
            return new AiMessageResponse(answer.answer(), topic, false, modelOrNull(answer.model()), requestId,
                    sources(context));
        } catch (ApiException e) {
            log.warn("ai request requestId={} outcome={} latencyMs={}", requestId, e.code(), latency(startedAt));
            throw e;
        } catch (DataAccessException e) {
            throw translate(e, requestId, startedAt);
        } catch (AiProviderFailure e) {
            if (e.isRefusal()) {
                // The hook is consulted, so that a policy can observe a
                // refusal of the provider. Its decision cannot resurrect the
                // refusal: the provider refused to answer, and that is the
                // answer the client gets.
                moderation.review(Kind.PROVIDER_REFUSAL, e.getMessage());
            }
            log.warn("ai request requestId={} outcome=AI005 provider={} latencyMs={}",
                    requestId, provider.name(), latency(startedAt));
            throw AiErrors.ai005();
        } catch (RuntimeException e) {
            log.error("ai request requestId={} outcome=AI007 type={} latencyMs={}",
                    requestId, e.getClass().getName(), latency(startedAt));
            throw AiErrors.ai007();
        }
    }

    /**
     * THE STATE OF THE ASSISTANT — what the interface shows before the member
     * asks anything.
     *
     * @param authorization the raw {@code Authorization} header
     * @return the state of the assistant
     */
    public AiStatusResponse status(String authorization) {
        String token = token(authorization);
        String model = properties.getModel();
        return new AiStatusResponse(
                properties.isEnabled(),
                modelOrNull(model),
                quota.remaining(token),
                true);
    }

    // ── the checks ───────────────────────────────────────────────────────────

    /**
     * The question of the member.
     *
     * <p>The length is measured AFTER the trimming, and a blank question and
     * a question that is too long are the same refusal: AI001.
     */
    private String question(AiMessageRequest request) {
        if (request == null || request.question() == null) {
            throw AiErrors.ai001();
        }
        String trimmed = request.question().trim();
        if (trimmed.isEmpty() || trimmed.length() > properties.getMaxQuestionLength()) {
            throw AiErrors.ai001();
        }
        return trimmed;
    }

    /**
     * The topic of the member: free text, and it may be absent.
     */
    private String topic(AiMessageRequest request) {
        if (request == null || request.topic() == null) {
            return null;
        }
        String trimmed = request.topic().trim();
        if (trimmed.length() > 120) {
            throw AiErrors.ai001();
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * The token of the caller.
     *
     * <p>The shared {@link com.skillbridge.backend.api.auth.BearerTokens} is the
     * one place where an {@code Authorization} header is read. Its refusals are
     * caught here and translated into AI002: the client of the assistant must
     * never see the code of the shared guard.
     */
    private String token(String authorization) {
        try {
            return BearerTokens.require(authorization);
        } catch (ApiException e) {
            throw AiErrors.ai002();
        }
    }

    // ── the provider ─────────────────────────────────────────────────────────

    private ProviderAnswer askProvider(String requestId, String userPrompt, List<ContextBlock> context) {
        MDC.put("requestId", requestId);
        try {
            if (moderation.review(Kind.QUESTION, userPrompt) == AiModerationHook.Decision.REFUSED) {
                log.warn("ai request requestId={} outcome=AI005 reason=moderation", requestId);
                throw AiErrors.ai005();
            }
            return provider.ask(requestId, AiSystemPrompt.TEXT, userPrompt, context);
        } finally {
            MDC.remove("requestId");
        }
    }

    private static String userPrompt(String question, String topic) {
        if (topic == null) {
            return question;
        }
        return question + "\n\nThe member picked this topic: " + topic;
    }

    // ── the translation of the database's refusals ───────────────────────────

    /**
     * Translates a refusal of the database into the codes of the assistant.
     *
     * <p>Every other SQLSTATE is re-thrown untouched: the shared handler maps
     * it exactly as it always does, and the assistant does not get a table of
     * its own for the codes of the project.
     *
     * @param failure   the refusal of the data access layer
     * @param requestId the identifier of the request
     * @param startedAt when the request started
     * @return the exception to throw
     */
    private ApiException translate(DataAccessException failure, String requestId, long startedAt) {
        String state = sqlStateOf(failure);
        if (STATE_ACCOUNT_NOT_ACTIVE.equals(state)) {
            log.warn("ai request requestId={} outcome=AI003 sqlstate={} latencyMs={}",
                    requestId, state, latency(startedAt));
            return AiErrors.ai003();
        }
        if (state != null && TOKEN_STATES.contains(state)) {
            log.warn("ai request requestId={} outcome=AI002 sqlstate={} latencyMs={}",
                    requestId, state, latency(startedAt));
            return AiErrors.ai002();
        }
        // The statement, the SQL text and the message of the database are not
        // logged here: only the SQLSTATE, which is the project's own code.
        log.error("ai request requestId={} outcome=UNMAPPED_SQLSTATE sqlstate={} latencyMs={}",
                requestId, state, latency(startedAt));
        throw failure;
    }

    /**
     * The SQLSTATE of a refusal, found in the chain of causes.
     *
     * @param failure the refusal of the data access layer
     * @return the SQLSTATE, or null when there is none
     */
    private static String sqlStateOf(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SQLException sqlException) {
                return sqlException.getSQLState();
            }
            current = current.getCause();
        }
        return null;
    }

    // ── the small helpers ────────────────────────────────────────────────────

    /**
     * The model identifier of an answer.
     *
     * <p>A blank identifier is {@code null}: the contract says the field carries the
     * identifier of the model that answered, or {@code null} when there is none. An
     * empty string is neither, and a client would have to guess what it means.
     */
    private static String modelOrNull(String model) {
        return model == null || model.isBlank() ? null : model;
    }

    private static List<String> sources(List<ContextBlock> context) {
        return context.stream().map(ContextBlock::category).toList();
    }

    private static int contextChars(List<ContextBlock> context) {
        int total = 0;
        for (ContextBlock block : context) {
            total += block.content().length();
        }
        return total;
    }

    private static long latency(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000L;
    }
}
