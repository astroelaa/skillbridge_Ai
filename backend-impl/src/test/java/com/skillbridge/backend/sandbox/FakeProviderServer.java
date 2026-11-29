package com.skillbridge.backend.sandbox;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

/**
 * A LOCAL FAKE OF A PROVIDER — an OpenAI-compatible endpoint on the loopback.
 *
 * <p><strong>WHY THIS EXISTS</strong><br>
 * The behaviour of the real adapter can only be proved against something that
 * answers like a provider: a refusal of a provider is not the same thing as a
 * refusal of a mock, and a key that never travels is a fact about the
 * adapter, not about the mock.
 *
 * <p><strong>WHAT IT IS NOT</strong><br>
 * It is not a provider, not a key and not a network: it listens on
 * {@code 127.0.0.1} on a port the operating system picks, it answers with a
 * body written in this file, and it never sees a real key — the tests hand it
 * a string that is only a test.
 *
 * <p><strong>WHAT IT REFUSES</strong><br>
 * Every call is answered with the status this class was built with, and the
 * body repeats the key and the address of the deployment. A body that carries
 * a key must never travel further than the adapter that read it.
 */
final class FakeProviderServer {

    /** The status every answer carries. */
    private static final int STATUS = 500;

    /** The body every answer carries: it repeats the key and the address. */
    private static final String BODY = """
            {"error":{"message":"the provider refused: a-key-that-is-only-a-test at http://127.0.0.1"}}""";

    /** How many calls the fake received. */
    private static final AtomicInteger CALLS = new AtomicInteger();

    /** The server itself. */
    private static final HttpServer SERVER;

    /** The base url of the fake — the adapter appends "/chat/completions". */
    static final String BASE_URL;

    static {
        try {
            SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
        SERVER.createContext("/v1/chat/completions", exchange -> {
            CALLS.incrementAndGet();
            byte[] bytes = BODY.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(STATUS, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        SERVER.start();
        BASE_URL = "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/v1";
        Runtime.getRuntime().addShutdownHook(new Thread(() -> SERVER.stop(0)));
    }

    /** The base url of the fake — the adapter appends "/chat/completions". */
    static String baseUrl() {
        return BASE_URL;
    }

    /** How many calls the fake received so far. */
    static int calls() {
        return CALLS.get();
    }

    /** The body the fake answers with. */
    static String body() {
        return BODY;
    }

    private FakeProviderServer() {
    }
}
