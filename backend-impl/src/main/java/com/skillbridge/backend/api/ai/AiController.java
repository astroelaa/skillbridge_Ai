package com.skillbridge.backend.api.ai;

import java.util.List;

import com.skillbridge.backend.api.RestApi;
import com.skillbridge.backend.api.ai.dto.AiMessageRequest;
import com.skillbridge.backend.api.ai.dto.AiMessageResponse;
import com.skillbridge.backend.api.ai.dto.AiStatusResponse;
import com.skillbridge.backend.api.ai.dto.AiTopicsResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * THE ROUTES OF THE ASSISTANT — three of them.
 *
 * <p><strong>THE PREFIX</strong><br>
 * The class is marked {@link RestApi}, so the prefix of the API ({@code /api}
 * by default) is added to the mapping below and the routes are served under
 * {@code /api/ai}.
 *
 * <p><strong>THE THREE ROUTES</strong><br>
 * <ul>
 *   <li>{@code POST /api/ai/messages} — asks the assistant;</li>
 *   <li>{@code GET /api/ai/status} — the state of the assistant for the caller;</li>
 *   <li>{@code GET /api/ai/topics} — the quick prompts, from the catalogue.</li>
 * </ul>
 *
 * <p><strong>ONE ERROR PATH</strong><br>
 * Every refusal of this layer is an
 * {@link com.skillbridge.backend.api.ApiException}, and the shared
 * {@link com.skillbridge.backend.api.ApiExceptionHandler} shapes it into the
 * project's one envelope. There is no advice of the AI package, no second
 * envelope and no code of the shared guard that reaches the client.
 *
 * <p><strong>THE BODY MAY BE ABSENT</strong><br>
 * A request without a body is answered with AI001 rather than with a
 * refusal of the framework, because a missing body is a missing question.
 */
@RestApi
@RestController
@RequestMapping("/ai")
public class AiController {

    private final AiService service;
    private final AiTopicSource topicSource;

    /**
     * @param service     the assistant
     * @param topicSource where the topics come from
     */
    public AiController(AiService service, AiTopicSource topicSource) {
        this.service = service;
        this.topicSource = topicSource;
    }

    /**
     * {@code POST /api/ai/messages} — asks the assistant.
     *
     * @param authorization the raw {@code Authorization} header
     * @param request       the body of the request
     * @return the answer of the assistant
     */
    @PostMapping("/messages")
    public AiMessageResponse messages(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) AiMessageRequest request) {
        return service.ask(authorization, request);
    }

    /**
     * {@code GET /api/ai/status} — the state of the assistant for the caller.
     *
     * <p>The answer carries the enabled flag, the model, the calls the caller
     * has left in this hour and the availability of the fallback. It never
     * carries the api key, the base url or any member data.
     *
     * @param authorization the raw {@code Authorization} header
     * @return the state of the assistant
     */
    @GetMapping("/status")
    public AiStatusResponse status(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return service.status(authorization);
    }

    /**
     * {@code GET /api/ai/topics} — the quick prompts.
     *
     * <p>The topics come from the skills catalogue and are never hard-coded.
     * The route needs no token: the catalogue is public data.
     *
     * @return the topics
     */
    @GetMapping("/topics")
    public AiTopicsResponse topics() {
        List<String> topics = topicSource.topics();
        return new AiTopicsResponse(topics == null ? List.of() : topics);
    }
}
