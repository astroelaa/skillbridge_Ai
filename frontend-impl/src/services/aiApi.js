/**
 * SkillBridge AI — the HTTP client of the assistant.
 *
 * WHAT THIS FILE IS
 *
 * The one place where the browser talks to the AI. It does three things and
 * nothing else:
 *
 *   1. it asks the ONE shared HTTP client to make the call, so the base URL
 *      is resolved in one place and no screen ever builds a URL;
 *   2. it turns every outcome into ONE result shape, so a screen never has to
 *      ask "was this an answer or a fallback?";
 *   3. it decides, once, when the local scripted matcher may answer instead
 *      of the server.
 *
 * WHAT IT DELIBERATELY DOES NOT DO
 *
 * It never reads a raw response: the body is parsed by `httpClient.js` and
 * arrives here already shaped. It never knows which model is behind the
 * server: the model identifier is whatever the server chose to say, and the
 * provider itself, its key and its address live on the server and never come
 * near this file.
 *
 * THE MODE GATE
 *
 *   • DEMO  — the scripted matcher answers and NOT ONE call is made. The
 *     demo build must not consume a quota, and it must not be able to reach
 *     the server even by accident.
 *   • GUEST — no token, so no call is made either. The guest gets the
 *     scripted answer, labelled, and no quota of anybody is consumed.
 *   • REAL  — the call is made, with the bearer token.
 *
 * THE FAILURES
 *
 *   • 400 (AI001) — the message is shown. No retry, no fallback: a
 *     malformed question is the caller's to fix.
 *   • 401 (AI002) — the token is cleared and the caller is told it is
 *     unauthenticated. NEVER a fallback: a silent downgrade here would
 *     hide an expired session behind a working screen.
 *   • 403 (AI003) — the notice is shown and the assistant does NOT answer:
 *     a suspended member gets no answer at all.
 *   • 429 (AI004) — the local fallback plus the quota notice.
 *   • 500 / 502 / 503 (AI007 / AI005 / AI006) — the local fallback, labelled.
 *
 * ONE RENEWAL, ONE RETRY
 *
 * The renewal is the `httpClient`'s job: it asks its `onUnauthorized` hook
 * once, and retries once. This module only supplies the hook, and the hook
 * only ever asks for a fresh token when one was injected. A call that is
 * refused again is a failure and is reported as one.
 *
 * THE TWO HOOKS, EXACTLY
 *
 * `renewAccessToken` — OPTIONAL. It is asked for a fresh access token when
 * a call comes back 401 with a bearer token. It is asked ONCE per call, and
 * it is asked only when it was handed to this module: without it there is no
 * renewal and no retry, and the call is a single call. When it hands back
 * nothing — no token, or a failure of its own — the refusal is reported as
 * it came. There is no loop: a call that is refused twice is a failure, and
 * the request is never sent a third time.
 *
 * `onUnauthenticated` — OPTIONAL. It is called when the call ends in a 401
 * that no renewal could repair, and it is the place where the application
 * reacts (routing to the sign-in page, clearing the session). It is called
 * ONCE per call, it is never called for another status, and a handler that
 * throws cannot replace the refusal that was already received. It never
 * produces an answer: a 401 NEVER falls back to the scripted corpus, so a
 * person whose session expired is told so instead of being shown a sentence
 * that pretends to be an answer.
 *
 * In the sandbox harness the client is built WITHOUT `renewAccessToken` and
 * WITH `onUnauthenticated` (the harness routes to `/login`): one call, one
 * refusal, one message — and never a silent fallback.
 */

import { ApiError, createHttpClient } from "./httpClient.js";
import { apiBaseUrl } from "./apiConfig.js";
import { clearAccessToken, readAccessToken } from "./authSession.js";
import { demoMode } from "./demoMode.js";
import { matchScriptedAnswer } from "./aiFallback.js";

/**
 * The three paths the browser is allowed to ask for.
 *
 * They are PATH FRAGMENTS: the shared HTTP client puts them under the base
 * URL, so the URL is built in one place and only in one place.
 */
export const AI_ENDPOINTS = {
  messages: "/ai/messages",
  status: "/ai/status",
  topics: "/ai/topics",
};

/** The context categories the server is willing to resolve for the caller. */
export const CONTEXT_SELECTORS = ["skills", "requests", "sessions", "wallet"];

/* -------------------------------------------------------------------------
 * The notices. They are short, they are not errors, and they never pretend
 * that a scripted answer is a model answer.
 * ---------------------------------------------------------------------- */

export const DEMO_NOTICE =
  "Demo build: this answer comes from the scripted corpus in the browser. No server was called.";
export const GUEST_NOTICE =
  "You are not signed in, so this answer comes from the scripted corpus in the browser.";
export const QUOTA_NOTICE =
  "You have used up the assistant's questions for this hour. Try again later.";
export const PROVIDER_DOWN_NOTICE =
  "The assistant could not reach its model just now, so this is a scripted answer.";
export const DISABLED_NOTICE =
  "The assistant is switched off in this deployment, so this is a scripted answer.";
export const SERVER_ERROR_NOTICE =
  "The assistant hit a problem on the server, so this is a scripted answer.";
export const OFFLINE_NOTICE =
  "The server could not be reached, so this is a scripted answer.";
export const SERVER_FALLBACK_NOTICE =
  "The server answered with a scripted answer instead of a model answer.";
export const UNAUTHENTICATED_MESSAGE =
  "Your session has expired. Sign in again to use the assistant.";
export const SUSPENDED_MESSAGE =
  "This account is not active, so the assistant cannot answer right now.";

/* -------------------------------------------------------------------------
 * The result shape. Every path returns these keys, in this order, so a
 * screen can read a field without first asking which path was taken.
 * ---------------------------------------------------------------------- */

function emptyResult(overrides = {}) {
  return {
    answer: "",
    topic: null,
    fallbackUsed: false,
    model: null,
    requestId: null,
    sources: [],
    fromServer: false,
    notice: null,
    unauthenticated: false,
    error: null,
    ...overrides,
  };
}

/* -------------------------------------------------------------------------
 * The environment.
 * ---------------------------------------------------------------------- */

/**
 * The environment of this build.
 *
 * In a browser it is Vite's `import.meta.env`; outside a browser there is
 * none, and the questions below are answered from the defaults.
 */
function currentEnv() {
  return typeof import.meta !== "undefined" && import.meta.env ? import.meta.env : undefined;
}

/**
 * The root of the API.
 *
 * The project's own `apiBaseUrl()` decides it (`VITE_API_URL`, and "/api" when
 * nothing is set). The sandbox may point the assistant at another host with
 * `VITE_AI_API_BASE`; that is a base URL of THIS API, never of a provider.
 */
export function defaultBaseUrl(env = currentEnv()) {
  const fromSandbox =
    env && typeof env.VITE_AI_API_BASE === "string" ? env.VITE_AI_API_BASE.trim() : "";
  if (fromSandbox) return fromSandbox;
  return apiBaseUrl(env);
}

/**
 * The base URL, with the `/api` prefix the project always uses.
 *
 * The shared HTTP client puts the path under this root, so the URL of a call
 * always ends in `/api/ai/messages`, `/api/ai/status` or `/api/ai/topics` —
 * and never in anything else.
 */
export function normalizeBaseUrl(baseUrl) {
  const raw = String(baseUrl ?? "").trim().replace(/\/+$/, "");
  if (!raw) return "/api";
  return /\/api(\/|$)/i.test(raw) ? raw : `${raw}/api`;
}

/* -------------------------------------------------------------------------
 * The client.
 * ---------------------------------------------------------------------- */

/**
 * Builds the AI client.
 *
 * Everything it needs from the outside can be handed in, so the client can
 * be exercised without a browser and without a server:
 *
 * @param {object} [options]
 * @param {string} [options.baseUrl]        the root of the API
 * @param {Function} [options.fetchImpl]    the fetch to use
 * @param {Function} [options.onUnauthenticated]  what to do when the token is refused
 * @param {Function} [options.renewAccessToken]  how to get a fresh token, if at all
 */
export function createAiApi(options = {}) {
  const baseUrl = normalizeBaseUrl(options.baseUrl ?? defaultBaseUrl());

  const client = createHttpClient({
    baseUrl,
    fetchImpl: options.fetchImpl,
    /*
     * ONE RENEWAL, ONE RETRY.
     *
     * The shared client asks this hook once per call and retries once when
     * the hook hands back a token. This hook never refuses a call by itself:
     * it only knows how to ask for a fresh token, and it returns nothing when
     * there is no way to get one — in which case the refusal is reported as
     * it came.
     */
    onUnauthorized: async () => {
      if (typeof options.renewAccessToken !== "function") return null;
      try {
        const fresh = await options.renewAccessToken();
        return typeof fresh === "string" && fresh ? fresh : null;
      } catch {
        return null;
      }
    },
  });

  /** Tells the application that the token is gone. */
  function reportUnauthenticated(context) {
    if (typeof options.onUnauthenticated === "function") {
      try {
        options.onUnauthenticated(context);
      } catch {
        /* A handler that fails must not replace the answer of the server. */
      }
    }
  }

  /** The scripted answer, with its label. */
  function fallbackResult(question, topic, notice) {
    return emptyResult({
      answer: matchScriptedAnswer(question, topic || ""),
      topic: topic || null,
      fallbackUsed: true,
      model: null,
      fromServer: false,
      notice: notice || null,
    });
  }

  /** A refusal that is shown, never answered around. */
  function failureResult(code, message, topic, extra = {}) {
    return emptyResult({
      topic: topic || null,
      error: { code, message },
      ...extra,
    });
  }

  /** The answer of the server, shaped. */
  function serverResult(payload, topic) {
    const body = payload && typeof payload === "object" ? payload : {};
    const answer = typeof body.answer === "string" ? body.answer : "";
    const serverTopic = typeof body.topic === "string" && body.topic ? body.topic : topic || null;
    const requestId =
      typeof body.requestId === "string" && body.requestId
        ? body.requestId
        : typeof body.request_id === "string" && body.request_id
          ? body.request_id
          : null;
    const sources = Array.isArray(body.sources)
      ? body.sources.filter((item) => typeof item === "string")
      : [];

    /*
     * A server that answers 200 with `fallbackUsed: true` has answered with a
     * scripted sentence. It is rendered as a fallback, and never as a model
     * answer — the model identifier is dropped on purpose.
     */
    if (body.fallbackUsed === true) {
      return emptyResult({
        answer,
        topic: serverTopic,
        fallbackUsed: true,
        model: null,
        requestId,
        sources,
        fromServer: true,
        notice: SERVER_FALLBACK_NOTICE,
      });
    }

    return emptyResult({
      answer,
      topic: serverTopic,
      fallbackUsed: false,
      model: typeof body.model === "string" && body.model ? body.model : null,
      requestId,
      sources,
      fromServer: true,
    });
  }

  /**
   * Turns a failure into the ONE result shape.
   *
   * The switch is on the status first and on the code second, because the
   * code is the server's and the status is the one that cannot be wrong.
   */
  function failureFromError(error, question, topic) {
    const status = error instanceof ApiError ? error.status : 0;
    const code = error instanceof ApiError ? error.code : "REQUEST_FAILED";
    const message =
      error instanceof ApiError && error.message ? error.message : "The assistant could not answer.";

    /* 401 — the token is gone. Clear it, tell the caller, and NEVER fall back. */
    if (status === 401) {
      clearAccessToken();
      reportUnauthenticated({ code, path: error?.path || AI_ENDPOINTS.messages });
      return emptyResult({
        topic: topic || null,
        fallbackUsed: false,
        fromServer: false,
        unauthenticated: true,
        error: { code: code || "AI002", message: UNAUTHENTICATED_MESSAGE },
      });
    }

    /* 403 — the account is not active. The assistant does not answer at all. */
    if (status === 403) {
      return failureResult(code || "AI003", SUSPENDED_MESSAGE, topic);
    }

    /* 400 — a malformed request. The message is shown; there is no retry. */
    if (status === 400) {
      return failureResult(code || "AI001", message, topic);
    }

    /* 429 — the hourly quota. The local fallback may answer, and says so. */
    if (status === 429) {
      return fallbackResult(question, topic, QUOTA_NOTICE);
    }

    /* 502 / 503 / 500 — the model, the deployment or the server failed. */
    if (status === 502 || status === 503 || status === 500) {
      const notice =
        code === "AI006" || status === 503
          ? DISABLED_NOTICE
          : code === "AI005" || status === 502
            ? PROVIDER_DOWN_NOTICE
            : SERVER_ERROR_NOTICE;
      return fallbackResult(question, topic, notice);
    }

    /* The server was never reached. */
    if (status === 0) {
      return fallbackResult(question, topic, OFFLINE_NOTICE);
    }

    /* Anything else: the refusal is shown, not answered around. */
    return failureResult(code, message, topic);
  }

  /**
   * Asks the assistant a question.
   *
   * @param {object} input
   * @param {string} input.question   what was asked
   * @param {string} [input.topic]    the topic the person is in
   * @param {object} [input.context]  the categories the caller wants resolved
   * @returns {Promise<object>} the ONE result shape
   */
  async function ask({ question, topic = null, context = null } = {}) {
    const trimmed = typeof question === "string" ? question.trim() : "";

    /* A blank question is a malformed request: AI001, and no call at all. */
    if (!trimmed) {
      return failureResult("AI001", "Type a question before you send it.", topic);
    }

    const safeTopic = typeof topic === "string" ? topic.trim().slice(0, 120) : "";

    /* DEMO — the scripted matcher answers and the server is never called. */
    if (demoMode()) {
      return fallbackResult(trimmed, safeTopic, DEMO_NOTICE);
    }

    /* A GUEST — no token, so no call, so no quota of anybody is consumed. */
    const token = readAccessToken();
    if (!token) {
      return fallbackResult(trimmed, safeTopic, GUEST_NOTICE);
    }

    const body = { question: trimmed };
    if (safeTopic) body.topic = safeTopic;
    const selectors = contextSelectors(context);
    if (selectors) body.context = selectors;

    try {
      const payload = await client.post(AI_ENDPOINTS.messages, body, { token });
      return serverResult(payload, safeTopic || null);
    } catch (error) {
      return failureFromError(error, trimmed, safeTopic || null);
    }
  }

  /**
   * The state of the assistant for THIS caller.
   *
   * It is the honest state instead of discovering an outage by failing. The
   * quota is per caller, so a caller without a token has no status: no call
   * is made for one.
   */
  async function status() {
    const empty = {
      ok: false,
      enabled: false,
      model: null,
      remainingThisHour: 0,
      fallbackAvailable: true,
      error: null,
      unauthenticated: false,
    };

    if (demoMode()) return { ...empty, error: { code: "DEMO", message: DEMO_NOTICE } };

    const token = readAccessToken();
    if (!token) {
      return {
        ...empty,
        unauthenticated: true,
        error: { code: "AI002", message: UNAUTHENTICATED_MESSAGE },
      };
    }

    try {
      const payload = await client.get(AI_ENDPOINTS.status, { token });
      const body = payload && typeof payload === "object" ? payload : {};
      return {
        ok: true,
        enabled: body.enabled === true,
        model: typeof body.model === "string" && body.model ? body.model : null,
        remainingThisHour: Number.isFinite(body.remainingThisHour) ? body.remainingThisHour : 0,
        fallbackAvailable: body.fallbackAvailable !== false,
        error: null,
        unauthenticated: false,
      };
    } catch (error) {
      const httpStatus = error instanceof ApiError ? error.status : 0;
      const code = error instanceof ApiError ? error.code : "REQUEST_FAILED";
      if (httpStatus === 401) {
        clearAccessToken();
        reportUnauthenticated({ code, path: AI_ENDPOINTS.status });
        return {
          ...empty,
          unauthenticated: true,
          error: { code: code || "AI002", message: UNAUTHENTICATED_MESSAGE },
        };
      }
      return {
        ...empty,
        error: {
          code,
          message: error instanceof ApiError ? error.message : "The status could not be read.",
        },
      };
    }
  }

  /**
   * The quick-prompt topics.
   *
   * They come from the public catalogue, so no token is needed and none is
   * sent. A catalogue that cannot be read leaves the caller with the local
   * sample prompts, which are placeholders and are labelled as such by the
   * surface that shows them.
   */
  async function topics() {
    if (demoMode()) return localTopics();

    try {
      const payload = await client.get(AI_ENDPOINTS.topics);
      const body = payload && typeof payload === "object" ? payload : {};
      if (Array.isArray(body.topics)) {
        return body.topics.filter((item) => typeof item === "string");
      }
      return localTopics();
    } catch {
      return localTopics();
    }
  }

  return { ask, status, topics, baseUrl };
}

/**
 * The local topics.
 *
 * The corpus of the sandbox, as a list of topic names. It is a placeholder:
 * the real topics are the catalogue's, and they are read from the server.
 */
function localTopics() {
  return ["Sailing", "Bread baking", "Photography", "Gardening"];
}

/**
 * The context selectors of a request.
 *
 * Only the four allowlisted categories survive, and only as a REQUEST for a
 * category: the value is never sent, because the server resolves the
 * category from the caller's own rows and ignores whatever the browser
 * claims.
 */
export function contextSelectors(context) {
  if (!context || typeof context !== "object") return null;
  const wanted = Array.isArray(context) ? context : Object.keys(context);
  const selectors = {};
  let any = false;
  for (const name of wanted) {
    if (CONTEXT_SELECTORS.includes(name)) {
      selectors[name] = true;
      any = true;
    }
  }
  return any ? selectors : null;
}

/** The client the application uses. */
export const aiApi = createAiApi();

export default aiApi;
