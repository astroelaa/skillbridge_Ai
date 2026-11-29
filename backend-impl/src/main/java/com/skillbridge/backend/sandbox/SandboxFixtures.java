package com.skillbridge.backend.sandbox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * THE FIXTURES OF THE SANDBOX — the synthetic data the sandbox answers from.
 *
 * <p><strong>THERE IS NO DATABASE HERE</strong><br>
 * The sandbox has no DataSource, no driver and no connection. The data comes
 * from two JSON files of {@code sandbox-ai/fixtures}: the callers and the
 * catalogue of the skills. They are read from the working directory, and the
 * directory is set with {@code skillbridge.sandbox.fixtures-dir} (the default
 * is {@code ../fixtures}, which is the fixtures directory when the application
 * is started from {@code sandbox-ai/backend-impl}).
 *
 * <p><strong>WHY THE FIXTURES HOLD THINGS THAT MUST NOT TRAVEL</strong><br>
 * The e-mail, the display name, the bio, the country, the free text of a
 * request, the note of a session, the ledger of the wallet and the identifier
 * of the other party are in the fixtures ON PURPOSE: the privacy test proves
 * that they never reach the provider. A fixture that held only harmless data
 * would prove nothing.
 */
@Component
public class SandboxFixtures {

    private final Path directory;
    private final ObjectMapper mapper;

    private JsonNode callers;
    private JsonNode catalogue;

    /**
     * @param directory the directory of the fixtures
     * @param mapper    the JSON reader of the project
     */
    public SandboxFixtures(@Value("${skillbridge.sandbox.fixtures-dir:../fixtures}") String directory,
                           ObjectMapper mapper) {
        this.directory = Paths.get(directory).toAbsolutePath().normalize();
        this.mapper = mapper;
    }

    /**
     * The caller of a token.
     *
     * @param token the bearer token of the caller
     * @return the rows of the caller, or null when the token is unknown
     */
    public JsonNode caller(String token) {
        JsonNode all = callers();
        if (all == null || token == null) {
            return null;
        }
        JsonNode node = all.path("callers").get(token);
        return node == null ? null : node;
    }

    /**
     * The names of the catalogue — the topics of the assistant.
     *
     * @return the names, in the order of the catalogue
     */
    public List<String> catalogueNames() {
        List<String> names = new ArrayList<>();
        JsonNode skills = catalogue();
        if (skills == null) {
            return names;
        }
        for (JsonNode skill : skills.path("skills")) {
            String name = skill.path("name").asString("");
            if (!name.isBlank() && !names.contains(name)) {
                names.add(name);
            }
        }
        return names;
    }

    private JsonNode callers() {
        if (callers == null) {
            callers = read("members.json");
        }
        return callers;
    }

    private JsonNode catalogue() {
        if (catalogue == null) {
            catalogue = read("catalogue.json");
        }
        return catalogue;
    }

    private JsonNode read(String name) {
        Path file = directory.resolve(name);
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("the fixture " + file + " is not there");
        }
        try {
            return mapper.readTree(file.toFile());
        } catch (Exception e) {
            throw new IllegalStateException("the fixture " + file + " could not be read");
        }
    }

    /**
     * The directory of the fixtures.
     *
     * @return the directory
     */
    public Path directory() {
        return directory;
    }
}
