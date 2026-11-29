package com.skillbridge.backend.api.ai.dto;

import java.util.List;

/**
 * THE TOPICS OF THE ASSISTANT — the quick prompts, derived from the catalogue.
 *
 * @param topics the names of the catalogue; never hard-coded
 */
public record AiTopicsResponse(List<String> topics) {
}
