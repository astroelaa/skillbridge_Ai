package com.skillbridge.backend.api.ai;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(prefix = "skillbridge.ai", name = "provider", havingValue = "fastapi")
public class FastApiAiProvider implements AiProvider {

    private static final String LEARNING_SUPPORT_PATH = "/api/ai/learning-support";
    private static final List<String> VALID_LEVELS = List.of("BEGINNER", "INTERMEDIATE", "ADVANCED");

    private final RestClient restClient;
    private final AiProviderProperties properties;
    private final ObjectMapper mapper;

    public FastApiAiProvider(AiProviderProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        String url = resolveServiceUrl(properties);
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(Math.max(1, properties.getConnectTimeoutMs())))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(Math.max(1, properties.getServiceTimeoutMs())));
        this.restClient = RestClient.builder()
                .baseUrl(url)
                .requestFactory(factory)
                .build();
    }

    @Override
    public ProviderAnswer ask(String requestId, String systemPrompt, String userPrompt, List<ContextBlock> context) {
        String internalKey = properties.getInternalKey();
        if (internalKey == null || internalKey.isBlank()) {
            throw AiErrors.ai006();
        }
        ParsedPrompt parsed = parsePrompt(userPrompt);
        SkillContext skillContext = resolveSkillContext(parsed.topic(), context);
        String skill = skillContext.skill();
        String level = skillContext.level();
        String goal = "Learn " + skill + " at the " + level.toLowerCase(Locale.ROOT)
                + " level with a worked example and suitable practice.";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skill", skill);
        body.put("level", level);
        body.put("goal", goal);
        if (context != null && !context.isEmpty()) {
            body.put("context", context.stream()
                    .map(block -> Map.of("category", block.category(), "content", block.content()))
                    .toList());
        }
        if (parsed.question() != null && !parsed.question().isBlank()) {
            body.put("question", parsed.question());
        }

        try {
            return restClient.post()
                    .uri(LEARNING_SUPPORT_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-SkillBridge-AI-Key", internalKey)
                    .header("X-Request-Id", requestId)
                    .body(body)
                    .exchange((req, res) -> {
                        int status = res.getStatusCode().value();
                        byte[] raw = res.getBody().readAllBytes();
                        if (status == 200) {
                            return toProviderAnswer(raw);
                        }
                        if (status == 400) {
                            throw AiErrors.ai001();
                        }
                        if (status == 502) {
                            throw AiProviderFailure.failed("FastAPI provider error");
                        }
                        if (status == 503) {
                            throw AiErrors.ai006();
                        }
                        throw AiErrors.ai007();
                    });
        } catch (AiProviderFailure e) {
            throw e;
        } catch (com.skillbridge.backend.api.ApiException e) {
            throw e;
        } catch (RestClientException e) {
            throw AiProviderFailure.failed("FastAPI service unreachable or timed out");
        } catch (RuntimeException e) {
            if (e.getCause() instanceof java.io.IOException) {
                throw AiProviderFailure.failed("FastAPI service I/O failure");
            }
            throw e;
        }
    }

    @Override
    public String name() {
        return "fastapi";
    }

    private ProviderAnswer toProviderAnswer(byte[] raw) {
        try {
            JsonNode root = mapper.readTree(new String(raw, StandardCharsets.UTF_8));
            String explanation = root.path("explanation").asText("");
            if (explanation.isBlank()) {
                throw AiProviderFailure.failed("FastAPI returned an empty explanation");
            }
            StringBuilder out = new StringBuilder(explanation.trim());
            appendText(out, "Worked example", root.path("workedExample"));
            appendSection(out, "Common mistakes", root.path("commonMistakes"));
            appendSection(out, "Next steps", root.path("nextSteps"));
            appendSection(out, "Exercises", root.path("exercises"));
            appendText(out, "Check your understanding", root.path("checkForUnderstanding"));
            String answer = truncate(out.toString(), properties.getMaxAnswerChars());
            String model = properties.getModel() == null || properties.getModel().isBlank()
                    ? "gemini"
                    : properties.getModel().trim();
            return new ProviderAnswer(answer, model, false);
        } catch (AiProviderFailure e) {
            throw e;
        } catch (Exception e) {
            throw AiProviderFailure.failed("FastAPI response could not be parsed");
        }
    }

    private static void appendSection(StringBuilder out, String title, JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray() || arrayNode.isEmpty()) {
            return;
        }
        out.append("\n\n").append(title).append(":");
        for (JsonNode item : arrayNode) {
            String text = item.asText("").trim();
            if (!text.isEmpty()) {
                out.append("\n- ").append(text);
            }
        }
    }

    private static void appendText(StringBuilder out, String title, JsonNode valueNode) {
        String text = valueNode == null ? "" : valueNode.asText("").trim();
        if (!text.isEmpty()) {
            out.append("\n\n").append(title).append(":\n").append(text);
        }
    }

    private SkillContext resolveSkillContext(String topic, List<ContextBlock> context) {
        String fallbackSkill = topic != null && !topic.isBlank() ? topic.trim() : "General";
        if (context == null) {
            return new SkillContext(fallbackSkill, "BEGINNER");
        }
        for (ContextBlock block : context) {
            if (!"skills".equals(block.category()) || block.content() == null || block.content().isBlank()) {
                continue;
            }
            try {
                JsonNode arr = mapper.readTree(block.content());
                if (!arr.isArray() || arr.isEmpty()) {
                    continue;
                }
                JsonNode chosen = arr.get(0);
                if (topic != null && !topic.isBlank()) {
                    for (JsonNode item : arr) {
                        String name = item.path("name").asText("");
                        if (name.equalsIgnoreCase(topic.trim())) {
                            chosen = item;
                            break;
                        }
                    }
                }
                String skillName = chosen.path("name").asText("").trim();
                String level = normalizeLevel(chosen.path("level").asText(""));
                return new SkillContext(
                        topic != null && !topic.isBlank() ? topic.trim() : (skillName.isEmpty() ? "General" : skillName),
                        level);
            } catch (Exception ignored) {
                return new SkillContext(fallbackSkill, "BEGINNER");
            }
        }
        return new SkillContext(fallbackSkill, "BEGINNER");
    }

    private static String normalizeLevel(String raw) {
        if (raw == null) {
            return "BEGINNER";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return VALID_LEVELS.contains(upper) ? upper : "BEGINNER";
    }

    private static ParsedPrompt parsePrompt(String userPrompt) {
        if (userPrompt == null) {
            return new ParsedPrompt(null, "");
        }
        String marker = "\n\nThe member picked this topic: ";
        int idx = userPrompt.indexOf(marker);
        if (idx >= 0) {
            String question = userPrompt.substring(0, idx).trim();
            String topic = userPrompt.substring(idx + marker.length()).trim();
            return new ParsedPrompt(topic.isEmpty() ? null : topic, question);
        }
        return new ParsedPrompt(null, userPrompt.trim());
    }

    private static String resolveServiceUrl(AiProviderProperties properties) {
        String url = properties.getServiceUrl();
        if (url == null || url.isBlank()) {
            url = properties.getBaseUrl();
        }
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("SKILLBRIDGE_AI_SERVICE_URL is not set for fastapi provider");
        }
        return url.trim().replaceAll("/+$", "");
    }

    private static String truncate(String text, int maxChars) {
        if (maxChars <= 0 || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars);
    }

    private record ParsedPrompt(String topic, String question) {
    }

    private record SkillContext(String skill, String level) {
    }
}
