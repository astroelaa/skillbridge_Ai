package com.skillbridge.backend.api.ai;

import java.util.List;

/**
 * THE SEAM OF THE TOPICS — where the quick prompts come from.
 *
 * <p><strong>THE TOPICS ARE NOT HARD-CODED</strong><br>
 * They are derived from the skills catalogue, the same catalogue the product
 * reads. A topic list that is written down in two places has already drifted
 * from itself once; this interface is the one place the question is asked, so
 * there is only one answer.
 *
 * <p><strong>ONLY PUBLIC CATALOGUE DATA</strong><br>
 * A name and a category of the catalogue. No member, no session, no request,
 * no wallet, no profile.
 *
 * <p><strong>THE PRODUCTION IMPLEMENTATION</strong><br>
 * The production implementation of this interface — a tiny class that reads
 * {@code SkillCatalogReader.catalog()} and takes the names of the catalogue —
 * is added at integration time, when this package is copied into the
 * production project. The sandbox does NOT ship it: the sandbox ships
 * {@code SandboxTopicSource}, which reads the synthetic catalogue fixture
 * instead. The interface is the same in both places, so nothing above it
 * changes.
 */
public interface AiTopicSource {

    /**
     * The topics of the assistant.
     *
     * @return the names of the catalogue; never empty by contract, but an
     *         implementation may answer with an empty list rather than with a
     *         failure
     */
    List<String> topics();
}
