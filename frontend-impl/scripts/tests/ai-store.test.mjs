/**
 * The AI store and the two surfaces — scenarios T-18, T-19 and T-20.
 */

import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import { fileURLToPath } from "node:url";

import { aiApi, createAiApi } from "../../src/services/aiApi.js";
import { matchScriptedAnswer } from "../../src/services/aiFallback.js";
import { writeAccessToken, clearAccessToken } from "../../src/services/authSession.js";
import { setDemoEnvironment } from "../../src/services/demoMode.js";
import { configureAiApi, MESSAGE_KIND, useAiStore } from "../../src/store/ai.js";

import { installSessionStorage, uninstallSessionStorage } from "./helpers/sessionStore.mjs";

const BASE_URL = "http://localhost:8081/api";
const QUESTION = "How do I read a nautical chart?";

/**
 * The two surfaces.
 *
 * The harness draws a page and a floating panel; both of them ask the same
 * store. These two objects are the same thing without the drawing, which is
 * what the scenario is about: the ANSWER must be the same one.
 */
const pageSurface = {
  id: "page",
  ask: (question, topic) => useAiStore.getState().ask(question, { topic, surface: "page" }),
};

const panelSurface = {
  id: "panel",
  ask: (question, topic) => useAiStore.getState().ask(question, { topic, surface: "panel" }),
};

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

function jsonResponse(status, body) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => JSON.stringify(body),
  };
}

/** The one envelope of the backend: a refusal, in the shape it travels in. */
function envelope(code, message, status) {
  return {
    error: {
      code,
      message,
      status,
      path: "/api/ai/messages",
      timestamp: new Date(0).toISOString(),
      details: {},
    },
  };
}

const SERVER_ANSWER = {
  answer: "The server answered: read the depth markings first.",
  topic: "Sailing",
  fallbackUsed: false,
  model: "sandbox-model",
  requestId: "req-1",
  sources: ["skills"],
};

test.beforeEach(() => {
  useAiStore.getState().reset();
});

test.afterEach(() => {
  setDemoEnvironment(null);
  uninstallSessionStorage();
  configureAiApi(aiApi);
});

test("T-18 — the two surfaces produce the SAME answer (the local matcher)", async () => {
  installSessionStorage();
  configureAiApi(aiApi);

  const page = await pageSurface.ask(QUESTION, "Sailing");
  const panel = await panelSurface.ask(QUESTION, "Sailing");

  assert.equal(page.answer, panel.answer, "the two surfaces may never disagree");
  assert.equal(page.answer, matchScriptedAnswer(QUESTION, "Sailing"));
  assert.equal(page.fallbackUsed, true);
  assert.equal(panel.fallbackUsed, true);
});

test("T-18 — the two surfaces produce the SAME answer (from the server)", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  configureAiApi(createAiApi({ baseUrl: BASE_URL, fetchImpl }));

  const page = await pageSurface.ask(QUESTION, "Sailing");
  const panel = await panelSurface.ask(QUESTION, "Sailing");

  assert.equal(page.answer, panel.answer);
  assert.equal(page.answer, SERVER_ANSWER.answer);
  assert.equal(page.fromServer, true);
  assert.equal(panel.fromServer, true);
  assert.equal(calls.length, 2, "each surface asked once");
});

test("T-18 — there is ONE matcher: the module exports exactly one function", async () => {
  const module = await import("../../src/services/aiFallback.js");
  const functions = Object.entries(module).filter(([, value]) => typeof value === "function");

  assert.equal(functions.length, 1, "a second function would be a second matcher");
  assert.equal(functions[0][0], "matchScriptedAnswer");
});

test("T-19 — the prototype note and the badge are held by the store", async () => {
  const state = useAiStore.getState();

  assert.equal(typeof state.prototypeNote, "string");
  assert.ok(state.prototypeNote.length > 0, "the note has words in it");
  assert.equal(typeof state.prototypeBadge, "string");
  assert.ok(state.prototypeBadge.length > 0, "the badge has words in it");
});

test("T-19 — the harness renders the note and the badge while the assistant is scripted", () => {
  const source = readFileSync(
    fileURLToPath(new URL("../../harness/App.jsx", import.meta.url)),
    "utf8",
  );

  assert.ok(source.includes("prototypeNote"), "the note is rendered");
  assert.ok(source.includes("prototypeBadge"), "the badge is rendered");
  assert.ok(source.includes('`${surface}-note`'), "the note has a hook the test can see");
  assert.ok(source.includes('`${surface}-badge`'), "the badge has a hook the test can see");
  assert.ok(source.includes("Scripted answer"), "a fallback is labelled as a scripted answer");
  assert.ok(source.includes("Model answer"), "and only a model answer says so");
});

test("T-19 — a fallback answer is never presented as a model answer", async () => {
  installSessionStorage();
  configureAiApi(aiApi);

  const result = await pageSurface.ask(QUESTION, "Sailing");
  const state = useAiStore.getState();
  const answer = state.messages[state.messages.length - 1];

  assert.equal(result.fallbackUsed, true);
  assert.equal(state.fallbackUsed, true, "the store says the last answer was a fallback");
  assert.equal(answer.from, "ai");
  assert.equal(answer.fallback, true);
  assert.equal(answer.model, null, "a fallback carries no model");
  assert.equal(answer.fromServer, false);
});

test("T-19 — a server answer is not labelled as a fallback", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  configureAiApi(createAiApi({ baseUrl: BASE_URL, fetchImpl }));

  await pageSurface.ask(QUESTION, "Sailing");
  const state = useAiStore.getState();
  const answer = state.messages[state.messages.length - 1];

  assert.equal(answer.fallback, false);
  assert.equal(answer.fromServer, true);
  assert.equal(answer.model, "sandbox-model");
  assert.equal(state.fallbackUsed, false);
});

test("T-20 — the AI path creates NO core state", () => {
  const state = useAiStore.getState();
  const keys = Object.keys(state);

  const forbidden = [
    "requests",
    "sessions",
    "payments",
    "payment",
    "notifications",
    "wallet",
    "ledger",
    "bookings",
    "orders",
    "transactions",
    "disputes",
    "profile",
  ];
  for (const key of forbidden) {
    assert.equal(keys.includes(key), false, `the store must not hold ${key}`);
  }

  /* The only collection in the store is the conversation itself. */
  const collections = keys.filter((key) => Array.isArray(state[key]));
  assert.deepEqual(collections, ["messages"], "the conversation is the only list in the store");

  /* And no collection of records hides inside the conversation. */
  for (const message of state.messages) {
    for (const key of Object.keys(message)) {
      assert.equal(forbidden.includes(key), false, `a message must not hold ${key}`);
    }
  }
});

test("T-20 — the modules perform NO write calls", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  const { fetchImpl, calls } = recordingFetch((call) => {
    if (call.url.endsWith("/api/ai/messages")) return jsonResponse(200, SERVER_ANSWER);
    if (call.url.endsWith("/api/ai/status")) {
      return jsonResponse(200, {
        enabled: true,
        model: "sandbox-model",
        remainingThisHour: 19,
        fallbackAvailable: true,
      });
    }
    return jsonResponse(200, { topics: ["Sailing"] });
  });
  const api = createAiApi({ baseUrl: BASE_URL, fetchImpl });
  configureAiApi(api);

  await pageSurface.ask(QUESTION, "Sailing");
  await api.status();
  await api.topics();

  assert.ok(calls.length >= 3);
  for (const call of calls) {
    assert.ok(
      ["GET", "POST"].includes(call.method),
      `the AI path must not write anything, it called ${call.method}`,
    );
    if (call.method === "POST") {
      assert.ok(
        call.url.endsWith("/api/ai/messages"),
        `the only write the AI may do is asking the assistant, it called ${call.url}`,
      );
    }
    assert.equal(
      /\/api\/ai\/(messages|status|topics)$/.test(new URL(call.url).pathname),
      true,
      `the browser may only call the three AI routes, it called ${call.url}`,
    );
  }
});

/* -------------------------------------------------------------------------
 * T-34 — THE THREE KINDS OF A LINE ARE TOLD APART.
 *
 * A model answer, a scripted fallback and a refusal are three different
 * things. The refusal used to be drawn with the label of a model answer:
 * the server had said "no", and the screen said "Model answer".
 * ---------------------------------------------------------------------- */

test("T-34 — a model answer, a scripted fallback and a refusal are three different lines", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-active");

  /* 1. the model answered */
  const { fetchImpl } = recordingFetch(() => jsonResponse(200, SERVER_ANSWER));
  configureAiApi(createAiApi({ baseUrl: BASE_URL, fetchImpl }));
  await pageSurface.ask(QUESTION, "Sailing");

  let state = useAiStore.getState();
  let line = state.messages[state.messages.length - 1];
  assert.equal(line.kind, MESSAGE_KIND.MODEL, "the answer of the model is a model line");
  assert.equal(line.failed, false);
  assert.equal(line.fallback, false);

  /* 2. the server refused (403) — a refusal, never an answer */
  useAiStore.getState().reset();
  const refusing = recordingFetch(() => jsonResponse(403, envelope("AI003", "not active", 403)));
  configureAiApi(createAiApi({ baseUrl: BASE_URL, fetchImpl: refusing.fetchImpl }));
  await pageSurface.ask(QUESTION, "Sailing");

  state = useAiStore.getState();
  line = state.messages[state.messages.length - 1];
  assert.equal(line.kind, MESSAGE_KIND.REFUSAL, "a refusal is a refusal, not an answer");
  assert.equal(line.failed, true);
  assert.equal(line.fallback, false);
  assert.equal(line.model, null, "a refusal carries no model");
  assert.ok(state.error, "the refusal is also reported as an error");

  /* 3. the scripted corpus answered */
  useAiStore.getState().reset();
  configureAiApi(aiApi);
  clearAccessToken();
  await pageSurface.ask(QUESTION, "Sailing");

  state = useAiStore.getState();
  line = state.messages[state.messages.length - 1];
  assert.equal(line.kind, MESSAGE_KIND.FALLBACK, "the scripted answer is a fallback line");
  assert.equal(line.fallback, true);
  assert.equal(line.model, null);

  /* and the question is a question */
  assert.equal(state.messages[0].kind, MESSAGE_KIND.QUESTION);
});

test("T-34 — the harness never labels a refusal as a model answer", () => {
  const source = readFileSync(
    fileURLToPath(new URL("../../harness/App.jsx", import.meta.url)),
    "utf8",
  );

  assert.ok(source.includes('MESSAGE_KIND.REFUSAL'), "the harness knows the kind of a refusal");
  assert.ok(source.includes('"No answer"'), "a refusal is drawn as no answer");
  assert.ok(source.includes('"Scripted answer"'), "a fallback is drawn as a scripted answer");
  assert.ok(source.includes('"Model answer"'), "and only a model answer says so");

  /* The order matters: the refusal is checked BEFORE the model answer. */
  const refusalAt = source.indexOf('MESSAGE_KIND.REFUSAL');
  const modelAt = source.indexOf('MESSAGE_KIND.MODEL');
  assert.ok(refusalAt > 0 && modelAt > 0);
  assert.ok(refusalAt < modelAt, "a refusal is never read as a model answer");
});

test("T-34 — a 401 is a refusal, and it is never answered around", async () => {
  installSessionStorage();
  writeAccessToken("sandbox-token-expired");

  let unauthenticated = 0;
  const { fetchImpl, calls } = recordingFetch(() => jsonResponse(401, envelope("AI002", "no token", 401)));
  configureAiApi(
    createAiApi({
      baseUrl: BASE_URL,
      fetchImpl,
      onUnauthenticated: () => {
        unauthenticated += 1;
      },
    }),
  );

  await pageSurface.ask(QUESTION, "Sailing");

  const state = useAiStore.getState();
  const line = state.messages[state.messages.length - 1];

  assert.equal(calls.length, 1, "one call, and no retry without a renewal");
  assert.equal(unauthenticated, 1, "the application is told once");
  assert.equal(line.kind, MESSAGE_KIND.REFUSAL);
  assert.equal(line.failed, true);
  assert.equal(line.fallback, false, "an expired session NEVER falls back");
  assert.equal(state.fallbackUsed, false);
});
