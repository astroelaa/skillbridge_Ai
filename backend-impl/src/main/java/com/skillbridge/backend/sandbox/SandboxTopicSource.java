package com.skillbridge.backend.sandbox;

import java.util.List;

import com.skillbridge.backend.api.ai.AiTopicSource;

import org.springframework.stereotype.Component;

/**
 * THE TOPICS OF THE SANDBOX — read from the synthetic catalogue.
 *
 * <p>This is the SANDBOXY implementation of {@link AiTopicSource}. The
 * production implementation — a tiny class that reads
 * {@code SkillCatalogReader.catalog()} — is added at integration time, when
 * the AI package is copied into the production project. The interface is the
 * same in both places, so nothing above it changes.
 *
 * <p>The topics are the names of the catalogue: public data, and the source
 * of the list is the catalogue itself, never a hard-coded list.
 */
@Component
public class SandboxTopicSource implements AiTopicSource {

    private final SandboxFixtures fixtures;

    /**
     * @param fixtures the synthetic data of the sandbox
     */
    public SandboxTopicSource(SandboxFixtures fixtures) {
        this.fixtures = fixtures;
    }

    @Override
    public List<String> topics() {
        return fixtures.catalogueNames();
    }
}
