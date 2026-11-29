/**
 * The AI HTTP client — scenarios T-12 … T-17.
 *
 * The client is exercised with an INJECTED fetch, so every assertion is
 * about the calls that were really made: how many, to where, with which
 * headers.
 */

import assert from "node:assert/strict";
import test from "node:test";

import { createAiApi } from "../../src/services/aiApi.js";
import { matchScriptedAnswer } from "../../src/services/aiFallback.js";
import { ACCESS_TOKEN_KEY, writeAccessToken } from "../../src/services/authSession.js";
import { setDemoEnvironment } from "../../src/services/demoMode.js";

import { installSessionStorage, uninstallSessionStorage } from "./helpers/sessionStore.mjs";

const BASE_URL = "http://localhost:8081/api";
const QUESTION = "How do I read a nautical chart?";

/** A fetch double that records every call. */
function recordingFetch(responder) {
  const calls = [];
  const fetchImpl = async (url, options = {}) => {
    const call = {
      url: String(url),
      method: options.method || "GET",
      headers: options.headers || {},
      body: options.body,
    };
    calls.push(call);
    return responder(call, calls.length);
  };
  return { fetchImpl, calls };
}

/** A JSON answer of the server. */
function jsonResponse(status, body) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => JSON.stringify(body),
  };
}

/** The envelope of a refusal. */
function envelope(code, message, status) {
  return { error: { code, message, status, path: "/api/ai/messages", timestamp: "", details: {} } };
}

/** The answer of a healthy server. */
const SERVER_ANSWER = {
  answer: "The server answered: read the depth markings first.",
  topic: "Sailing",
  fallbackUsed: false,
  model: "sandbox-model",
  requestId: "req-1",
  sources: ["skills"],
};

test.afterEach(() => {
  setDemoEnvironment(null);
  uninstallSessionStorage();
});

test("T-12 — real mode with a token: exactly ONE call, with the bearer header", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION, topic: "Sailing" });

  /* Exactly one call, and it is the messages route. */
  assert.equal(calls.length, 1, "the client must call the server exactly once");
  assert.equal(calls[0].method, "POST");
  assert.ok(
    calls[0].url.endsWith("/api/ai/messages"),
    `the call must go to /api/ai/messages, it went to ${calls[0].url}`,
  );

  /* The bearer header is there, and it is the token of the session. */
  assert.equal(calls[0].headers.Authorization, "Bearer sandbox-token-active");

  /* The body is the contract's body, and nothing else. */
  const body = JSON.parse(calls[0].body);
  assert.equal(body.question, QUESTION);
  assert.equal(body.topic, "Sailing");
  assert.equal("sessionId" in body, false, "the stateless release carries no session id");

  /* The server's answer is rendered, and it is not a fallback. */
  assert.equal(result.fromServer, true);
  assert.equal(result.fallbackUsed, false);
  assert.equal(result.model, "sandbox-model");
  assert.equal(result.requestId, "req-1");
  assert.equal(result.answer, SERVER_ANSWER.answer);
  assert.deepEqual(result.sources, ["skills"]);
});

test("T-12 — no provider key, no provider address, anywhere in the request", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  await api.ask({ question: QUESTION });

  const call = calls[0];
  const headerNames = Object.keys(call.headers).map((name) => name.toLowerCase());
  const forbidden = /api[-_]?key|secret|provider|base[-_]?url|x-api-key|authorization[-_]?key/;
  for (const name of headerNames) {
    assert.equal(forbidden.test(name), false, `the request must not carry a ${name} header`);
  }

  const body = JSON.parse(call.body);
  for (const name of Object.keys(body)) {
    assert.equal(forbidden.test(name.toLowerCase()), false, `the body must not carry a ${name} field`);
  }

  assert.equal(/sk-[A-Za-z0-9]/i.test(call.url), false, "the URL must not carry a key");
  assert.equal(/openai|anthropic|googleapis|groq|mistral|ollama/i.test(call.url), false);
  assert.equal(/openai|anthropic|googleapis|groq|mistral|ollama/i.test(call.body), false);
});

test("T-13 — real mode without a token: NO call at all, and a labelled fallback", async () => {
  installSessionStorage();

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION });

  assert.equal(calls.length, 0, "a guest must not reach the server: no quota is consumed");
  assert.equal(result.fallbackUsed, true);
  assert.equal(result.model, null);
  assert.equal(result.fromServer, false);
  assert.equal(result.answer, matchScriptedAnswer(QUESTION, ""));
  assert.ok(result.notice, "a fallback carries its notice");
});

test("T-14 — demo mode: NO call at all", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");
  setDemoEnvironment({ VITE_DEMO_MODE: "true", MODE: "demo" });

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION });

  assert.equal(calls.length, 0, "the demo build must not call the server");
  assert.equal(result.fallbackUsed, true);
  assert.equal(result.model, null);
  assert.equal(result.fromServer, false);
});

test("T-15 — a 401: the token is cleared, the caller is told, and NO fallback", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-expired");

  let unauthenticated = 0;
  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(401, envelope("AI002", "no token", 401)));
  const api = createAiApi({
    baseUrl: BASE_URL,
    fetchImpl,
    onUnauthenticated: () => {
      unauthenticated += 1;
    },
  });

  const result = await api.ask({ question: QUESTION });

  assert.equal(calls.length, 1);
  assert.equal(globalThis.sessionStorage.getItem(ACCESS_TOKEN_KEY), null, "the token is cleared");
  assert.equal(unauthenticated, 1, "the caller is told it is unauthenticated");
  assert.equal(result.unauthenticated, true);
  assert.equal(result.fallbackUsed, false, "a refused token NEVER falls back");
  assert.equal(result.answer, "", "no scripted answer is handed over");
  assert.equal(result.error.code, "AI002");
});

test("T-15 — one renewal and one retry at most", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-expired");

  let renewals = 0;
  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(401, envelope("AI002", "no token", 401)));
  const api = createAiApi({
    baseUrl: BASE_URL,
    fetchImpl,
    renewAccessToken: async () => {
      renewals += 1;
      return "sandbox-token-fresh";
    },
  });

  const result = await api.ask({ question: QUESTION });

  assert.equal(renewals, 1, "the renewal is asked for once");
  assert.equal(calls.length, 2, "the call is retried once and never twice");
  assert.equal(calls[1].headers.Authorization, "Bearer sandbox-token-fresh");
  assert.equal(result.unauthenticated, true);
  assert.equal(result.fallbackUsed, false);
  assert.equal(globalThis.sessionStorage.getItem(ACCESS_TOKEN_KEY), null);
});

test("T-16 — a 429: the local fallback AND the quota notice", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(429, envelope("AI004", "quota", 429)));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION, topic: "Sailing" });

  assert.equal(calls.length, 1);
  assert.equal(result.fallbackUsed, true, "the fallback may answer, because it is local");
  assert.equal(result.model, null);
  assert.equal(result.fromServer, false);
  assert.equal(result.answer, matchScriptedAnswer(QUESTION, "Sailing"));
  assert.ok(result.notice && /later/i.test(result.notice), "the quota notice says: try later");
});

test("T-17 — a 502 and a 503: the fallback, and it is LABELLED", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  for (const status of [502, 503]) {
    const { fetchImpl, calls } = recordingFetch(() => jsonResponse(status, envelope(`AI00${status === 502 ? 5 : 6}`, "down", status)));
    const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

    const result = await api.ask({ question: QUESTION });

    assert.equal(calls.length, 1);
    assert.equal(result.fallbackUsed, true);
    assert.equal(result.model, null, "a fallback never carries a model");
    assert.equal(result.fromServer, false);
    assert.ok(result.notice, `a ${status} answer is labelled`);
    assert.equal(result.answer, matchScriptedAnswer(QUESTION, ""));
  }
});

test("T-17 — a 500: the fallback, labelled", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl } = recordingFetch(() => jsonResponse(500, envelope("AI007", "boom", 500)));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION });

  assert.equal(result.fallbackUsed, true);
  assert.equal(result.model, null);
  assert.ok(result.notice);
});

test("a 400: the message is shown, and there is no fallback and no retry", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(400, envelope("AI001", "the question is blank", 400)));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION });

  assert.equal(calls.length, 1, "a malformed request is not retried");
  assert.equal(result.fallbackUsed, false, "a malformed request is not answered around");
  assert.equal(result.error.code, "AI001");
  assert.equal(result.error.message, "the question is blank");
  assert.equal(result.answer, "");
});

test("a 403: the assistant does not answer for a suspended member", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-suspended");

  const { fetchImpl } = recordingFetch(() => jsonResponse(403, envelope("AI003", "not active", 403)));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: QUESTION });

  assert.equal(result.fallbackUsed, false);
  assert.equal(result.answer, "", "a suspended member gets no answer at all");
  assert.equal(result.error.code, "AI003");
});

test("a blank question never reaches the server", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const result = await api.ask({ question: "   " });

  assert.equal(calls.length, 0);
  assert.equal(result.fallbackUsed, false);
  assert.equal(result.error.code, "AI001");
});

test("the status and the topics are asked for on their own routes", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch((call) => {
    if (call.url.endsWith("/api/ai/status")) {
      return jsonResponse(200, {
        enabled: true,
        model: "sandbox-model",
        remainingThisHour: 19,
        fallbackAvailable: true,
      });
    }
    return jsonResponse(200, { topics: ["Sailing", "Bread baking"] });
  });
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });

  const state = await api.status();
  const topics = await api.topics();

  assert.equal(calls.length, 2);
  assert.ok(calls[0].url.endsWith("/api/ai/status"));
  assert.ok(calls[1].url.endsWith("/api/ai/topics"));
  assert.equal(state.enabled, true);
  assert.equal(state.remainingThisHour, 19);
  assert.deepEqual(topics, ["Sailing", "Bread baking"]);
});
