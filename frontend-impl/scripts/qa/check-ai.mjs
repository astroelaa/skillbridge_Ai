/**
 * SkillBridge AI — the browser check.
 *
 * WHAT THIS SCRIPT IS
 *
 * A self-contained browser test: it starts the harness, drives a headless
 * Chrome over the DevTools Protocol, asks one question and asserts the three
 * browser scenarios:
 *
 *   T-21  the answer came from the server;
 *   T-22  the floating surface gives the same answer;
 *   T-23  EXACTLY ONE request to /api/ai/messages, it carries the bearer
 *         header, and no provider key is anywhere in the browser.
 *
 * HOW IT IS BUILT
 *
 * No puppeteer, no playwright, no test framework: Node's own `WebSocket`, its
 * own `http` server and its own `child_process`. The DevTools Protocol is
 * spoken directly.
 *
 * THE API UNDER TEST
 *
 * By default the script starts a small stub of the AI API, so the check can
 * run with nothing else on the machine. Point it at a real backend with
 * SB_QA_API_BASE and the same assertions run against that one.
 *
 * THE EXIT CODE
 *
 * Zero when every assertion held, one when one did not, and zero with a
 * "skipped" line when there is no Chrome to drive.
 */

import { spawn } from "node:child_process";
import { createServer } from "node:http";
import { existsSync, mkdtempSync, readFileSync, rmSync, statSync } from "node:fs";
import { tmpdir } from "node:os";
import { extname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { matchScriptedAnswer } from "../../src/services/aiFallback.js";

const HERE = fileURLToPath(new URL(".", import.meta.url));
const ROOT = resolve(HERE, "..", "..");

/** The answer the stub answers with. It is recognisable on purpose. */
const SERVER_ANSWER = "SERVER-ANSWER: read the chart from the shallowest mark outwards.";

/** The question the check asks. */
const QUESTION = "How do I read a nautical chart?";

/**
 * What the LOCAL scripted matcher would answer to that question.
 *
 * It is the answer the browser must NOT show when a real backend answered: a
 * scripted answer here would mean the page fell back instead of reaching the
 * server.
 */
const LOCAL_SCRIPTED_ANSWER = matchScriptedAnswer(QUESTION, "");

/* -------------------------------------------------------------------------
 * The things that must never be in the browser.
 * ---------------------------------------------------------------------- */

const SECRET_PATTERNS = [
  { name: "an api key", regex: /\b(?:sk-[A-Za-z0-9_-]{12,}|AIza[0-9A-Za-z_-]{20,})\b/ },
  {
    name: "a key in a configuration",
    regex: /\b(?:api[-_]?key|apikey|secret[-_]?key|access[-_]?key|provider[-_]?key|x-api-key)\b\s*[:=]\s*["'`][^"'`]{4,}/i,
  },
  {
    name: "a provider address",
    regex: /\b(?:api\.openai\.com|api\.anthropic\.com|generativelanguage\.googleapis\.com|api\.groq\.com|openrouter\.ai|api\.mistral\.ai|api\.cohere\.(?:com|ai))\b/i,
  },
  { name: "a provider name", regex: /\b(?:openai|anthropic|gemini|openrouter|mistralai|cohere)\b/i },
];

/* -------------------------------------------------------------------------
 * Small helpers.
 * ---------------------------------------------------------------------- */

const sleep = (ms) => new Promise((done) => setTimeout(done, ms));

function assert(condition, message) {
  if (!condition) throw new Error(message);
  console.log(`  ✔ ${message}`);
}

/** Every place a secret could hide in a piece of text. */
function secretsIn(text) {
  if (typeof text !== "string") return [];
  const found = [];
  for (const pattern of SECRET_PATTERNS) {
    const match = pattern.regex.exec(text);
    if (match) found.push({ pattern: pattern.name, sample: match[0].slice(0, 80) });
  }
  return found;
}

/* -------------------------------------------------------------------------
 * Chrome.
 * ---------------------------------------------------------------------- */

/** The Chrome to drive, or null. */
function findChrome() {
  const candidates = [
    process.env.CHROME_PATH,
    "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
    "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
    join(process.env.LOCALAPPDATA || "", "Google", "Chrome", "Application", "chrome.exe"),
    join(process.env.PROGRAMFILES || "", "Google", "Chrome", "Application", "chrome.exe"),
  ].filter(Boolean);

  for (const candidate of candidates) {
    if (existsSync(candidate)) return candidate;
  }
  return null;
}

/* -------------------------------------------------------------------------
 * The stub of the AI API.
 * ---------------------------------------------------------------------- */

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

/** Answers one request of the stub of the AI API. */
async function handleApi(request, response, url) {
  const send = (status, body) => {
    response.writeHead(status, {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Authorization, Content-Type, Accept",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    });
    response.end(JSON.stringify(body));
  };

  if (request.method === "OPTIONS") {
    response.writeHead(204, {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Authorization, Content-Type, Accept",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Max-Age": "600",
    });
    response.end();
    return;
  }

  if (url.pathname === "/api/ai/messages" && request.method === "POST") {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    let body = {};
    try {
      body = JSON.parse(Buffer.concat(chunks).toString("utf8") || "{}");
    } catch {
      body = {};
    }

    const authorization = String(request.headers.authorization || "");
    if (!authorization.startsWith("Bearer ")) {
      send(401, envelope("AI002", "The access token is missing.", 401));
      return;
    }
    const token = authorization.slice("Bearer ".length);
    if (token === "sandbox-token-suspended") {
      send(403, envelope("AI003", "The account is not active.", 403));
      return;
    }

    const topic = String(body.topic || "");
    if (topic === "quota") {
      send(429, envelope("AI004", "The hourly quota is used up.", 429));
      return;
    }
    if (topic === "provider-down") {
      send(502, envelope("AI005", "The provider failed.", 502));
      return;
    }
    if (topic === "disabled") {
      send(503, envelope("AI006", "The assistant is disabled in this deployment.", 503));
      return;
    }

    send(200, {
      answer: SERVER_ANSWER,
      topic: topic || null,
      fallbackUsed: false,
      model: "sandbox-model",
      requestId: "qa-request-id",
      sources: ["skills"],
    });
    return;
  }

  if (url.pathname === "/api/ai/status") {
    send(200, {
      enabled: true,
      model: "sandbox-model",
      remainingThisHour: 19,
      fallbackAvailable: true,
    });
    return;
  }

  if (url.pathname === "/api/ai/topics") {
    send(200, { topics: ["Sailing", "Bread baking", "Photography", "Gardening"] });
    return;
  }

  send(404, envelope("AI000", "Not found.", 404));
}

/** The content types the built harness is made of. */
const CONTENT_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".svg": "image/svg+xml",
  ".ico": "image/x-icon",
  ".map": "application/json; charset=utf-8",
};

/**
 * Forwards one request to another API.
 *
 * It is used when a REAL backend is named with SB_QA_API_BASE. The browser keeps
 * talking to the origin of the harness — the same shape as the product, where the
 * app and its /api share an origin — and this proxy carries the call to the
 * backend that was named. So the request the browser makes is a real one, with its
 * real bearer header, and it reaches the real server.
 */
async function proxyApi(request, response, url, externalApi) {
  const base = String(externalApi).replace(/\/+$/, "");
  const target = base + url.pathname.slice("/api".length) + url.search;

  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  const body = chunks.length ? Buffer.concat(chunks) : undefined;

  const headers = {};
  if (request.headers.authorization) headers.authorization = request.headers.authorization;
  if (request.headers["content-type"]) headers["content-type"] = request.headers["content-type"];

  try {
    const upstream = await fetch(target, { method: request.method, headers, body });
    const text = await upstream.text();
    response.writeHead(upstream.status, { "Content-Type": "application/json" });
    response.end(text);
  } catch (error) {
    response.writeHead(502, { "Content-Type": "application/json" });
    response.end(
      JSON.stringify(
        envelope("AI005", `the sandbox backend did not answer: ${error.message}`, 502),
      ),
    );
  }
}

/**
 * Starts the host of the check.
 *
 * It serves the BUILT HARNESS and, unless another API was named, the stub of
 * the AI API as well — on the SAME origin, exactly as the product does: the
 * app is served by the same host as its /api, so the browser asks it without
 * a preflight and the network tab holds ONE request.
 */
function startHost({ withApi, externalApi = null }) {
  return new Promise((resolveHost) => {
    const dist = join(ROOT, "dist");
    const server = createServer(async (request, response) => {
      const url = new URL(request.url, "http://127.0.0.1");

      if (url.pathname.startsWith("/api/")) {
        if (externalApi) {
          await proxyApi(request, response, url, externalApi);
          return;
        }
        if (withApi) {
          await handleApi(request, response, url);
          return;
        }
      }

      let file = join(dist, decodeURIComponent(url.pathname));
      if (!existsSync(file) || !statSync(file).isFile()) file = join(dist, "index.html");
      const body = readFileSync(file);
      response.writeHead(200, {
        "Content-Type": CONTENT_TYPES[extname(file)] || "application/octet-stream",
      });
      response.end(body);
    });

    server.listen(0, "127.0.0.1", () => {
      const { port } = server.address();
      resolveHost({
        port,
        url: `http://127.0.0.1:${port}/`,
        stop: () => new Promise((done) => server.close(() => done())),
      });
    });
  });
}

/* -------------------------------------------------------------------------
 * The harness.
 * ---------------------------------------------------------------------- */

/**
 * Builds the harness.
 *
 * The base URL of the AI API is read by the harness at BUILD time — it is
 * `import.meta.env.VITE_AI_API_BASE` — so the build has to happen with the
 * address of the API that is going to answer.
 */
async function ensureBuild(apiBase) {
  console.log("  · building the harness");
  await new Promise((done, failed) => {
    const build = spawn(process.execPath, [join(ROOT, "node_modules", "vite", "bin", "vite.js"), "build"], {
      cwd: ROOT,
      stdio: "ignore",
      env: { ...process.env, VITE_AI_API_BASE: apiBase },
    });
    build.on("exit", (code) => (code === 0 ? done() : failed(new Error(`the build failed (${code})`))));
    build.on("error", failed);
  });
}

/* -------------------------------------------------------------------------
 * The DevTools Protocol.
 * ---------------------------------------------------------------------- */

/** A very small CDP client. */
class Cdp {
  constructor(socket) {
    this.socket = socket;
    this.nextId = 0;
    this.pending = new Map();
    this.listeners = new Map();
    socket.addEventListener("message", (event) => this.receive(event.data));
  }

  static async connect(url) {
    const socket = new WebSocket(url);
    await new Promise((done, failed) => {
      socket.addEventListener("open", done, { once: true });
      socket.addEventListener("error", () => failed(new Error("the devtools socket failed")), {
        once: true,
      });
    });
    return new Cdp(socket);
  }

  receive(raw) {
    const message = JSON.parse(typeof raw === "string" ? raw : String(raw));
    if (message.id !== undefined && this.pending.has(message.id)) {
      const { done, failed } = this.pending.get(message.id);
      this.pending.delete(message.id);
      if (message.error) failed(new Error(message.error.message || "a devtools call failed"));
      else done(message.result || {});
      return;
    }
    const handlers = this.listeners.get(message.method) || [];
    for (const handler of handlers) handler(message.params || {}, message.sessionId);
  }

  on(method, handler) {
    if (!this.listeners.has(method)) this.listeners.set(method, []);
    this.listeners.get(method).push(handler);
  }

  send(method, params = {}, sessionId) {
    const id = ++this.nextId;
    const payload = sessionId ? { id, method, params, sessionId } : { id, method, params };
    return new Promise((done, failed) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        failed(new Error(`${method} timed out`));
      }, 60000);
      this.pending.set(id, {
        done: (value) => {
          clearTimeout(timer);
          done(value);
        },
        failed: (error) => {
          clearTimeout(timer);
          failed(error);
        },
      });
      this.socket.send(JSON.stringify(payload));
    });
  }

  /** Waits for one event. */
  once(method, sessionId, timeoutMs = 30000) {
    return new Promise((done, failed) => {
      const timer = setTimeout(() => failed(new Error(`${method} never came`)), timeoutMs);
      const handler = (params, eventSessionId) => {
        if (sessionId && eventSessionId && eventSessionId !== sessionId) return;
        clearTimeout(timer);
        done(params);
      };
      this.on(method, handler);
    });
  }

  close() {
    try {
      this.socket.close();
    } catch {
      /* Already gone. */
    }
  }
}

/** Starts Chrome and returns the browser's WebSocket URL. */
async function startChrome(chromePath, port) {
  const profile = mkdtempSync(join(tmpdir(), "skillbridge-ai-qa-"));
  const child = spawn(
    chromePath,
    [
      "--headless=new",
      "--disable-gpu",
      "--no-first-run",
      "--no-default-browser-check",
      "--disable-extensions",
      "--disable-background-networking",
      `--remote-debugging-port=${port}`,
      `--user-data-dir=${profile}`,
      "about:blank",
    ],
    { stdio: "ignore" },
  );

  const deadline = Date.now() + 30000;
  while (Date.now() < deadline) {
    try {
      const answer = await fetch(`http://127.0.0.1:${port}/json/version`);
      if (answer.ok) {
        const body = await answer.json();
        return { child, profile, webSocketUrl: body.webSocketDebuggerUrl };
      }
    } catch {
      /* Not up yet. */
    }
    await sleep(250);
  }

  child.kill();
  rmSync(profile, { recursive: true, force: true });
  throw new Error("Chrome did not come up");
}

/* -------------------------------------------------------------------------
 * The check.
 * ---------------------------------------------------------------------- */

async function main() {
  console.log("SkillBridge AI — the browser check (T-21, T-22, T-23)\n");

  const chromePath = process.env.SB_QA_SKIP_CHROME ? null : findChrome();
  if (!chromePath) {
    console.log("skipped: no Chrome");
    console.log(
      "  looked at CHROME_PATH, C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe and the other standard places",
    );
    if (process.env.SB_QA_SKIP_CHROME) {
      console.log("  · SB_QA_SKIP_CHROME is set, so the check did not run");
    }
    process.exit(0);
  }
  console.log(`  · Chrome: ${chromePath}`);

  let host = null;
  let chrome = null;
  let cdp = null;

  try {
    const externalApi = process.env.SB_QA_API_BASE || null;
    if (externalApi) {
      console.log(`  · the AI API: ${externalApi} (SB_QA_API_BASE)`);
    } else {
      console.log("  · the AI API: the stub of this script, on the origin of the harness");
    }

    /*
     * The harness and the API are served by ONE host, so the browser asks
     * the API without a preflight — the same shape as the product, where the
     * app and its /api share an origin. The harness is built with the
     * address of that /api.
     *
     * When a real backend is named, the host PROXIES /api to it, so the
     * browser's request is a real one and it reaches the real server, while
     * the browser still sees one same-origin request.
     */
    host = await startHost({ withApi: !externalApi, externalApi });
    const apiBase = "/api";
    await ensureBuild(apiBase);
    console.log(`  · the harness: ${host.url}`);

    const debugPort = 9400 + Math.floor(Math.random() * 400);
    chrome = await startChrome(chromePath, debugPort);
    cdp = await Cdp.connect(chrome.webSocketUrl);

    const { targetId } = await cdp.send("Target.createTarget", { url: "about:blank" });
    const { sessionId } = await cdp.send("Target.attachToTarget", { targetId, flatten: true });

    /* Everything the page asked for, recorded. */
    const requests = [];
    const extraHeaders = new Map();
    cdp.on("Network.requestWillBeSent", (params) => {
      requests.push({
        id: params.requestId || "",
        url: params.request?.url || "",
        method: params.request?.method || "",
        headers: params.request?.headers || {},
        postData: params.request?.postData || "",
        type: params.type || "",
      });
    });
    cdp.on("Network.requestWillBeSentExtraInfo", (params) => {
      extraHeaders.set(params.requestId, params.requestHeaders || {});
    });

    await cdp.send("Page.enable", {}, sessionId);
    await cdp.send("Runtime.enable", {}, sessionId);
    await cdp.send("Network.enable", {}, sessionId);

    const loaded = cdp.once("Page.loadEventFired", sessionId, 60000);
    await cdp.send("Page.navigate", { url: host.url }, sessionId);
    await loaded;

    /* A helper that runs in the page. */
    const evaluate = async (expression) => {
      const result = await cdp.send(
        "Runtime.evaluate",
        { expression, awaitPromise: true, returnByValue: true },
        sessionId,
      );
      if (result.exceptionDetails) {
        throw new Error(`the page threw: ${JSON.stringify(result.exceptionDetails)}`);
      }
      return result.result?.value;
    };

    /* The flow: prepare the signed-in state, ask through the floating panel. */
    await evaluate(`document.querySelector('[data-testid="scenario-signed-in"]').click(); true;`);
    await sleep(150);
    await evaluate(`document.querySelector('[data-testid="floating-open"]').click(); true;`);
    await sleep(150);
    await evaluate(`(() => {
      const el = document.querySelector('[data-testid="panel-input"]');
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
      setter.call(el, ${JSON.stringify(QUESTION)});
      el.dispatchEvent(new Event('input', { bubbles: true }));
      return el.value;
    })()`);
    await evaluate(`document.querySelector('[data-testid="panel-send"]').click(); true;`);

    /* Wait for the answer. */
    const readAnswer = (testid) => evaluate(`(() => {
      const el = document.querySelector('[data-testid="${testid}"]');
      if (!el) return null;
      return {
        text: el.getAttribute('data-text') || '',
        fromServer: el.getAttribute('data-from-server'),
        fallback: el.getAttribute('data-fallback'),
        failed: el.getAttribute('data-failed'),
      };
    })()`);

    let panelAnswer = null;
    const deadline = Date.now() + 30000;
    while (Date.now() < deadline) {
      panelAnswer = await readAnswer("panel-answer");
      if (panelAnswer && panelAnswer.text) break;
      await sleep(200);
    }
    assert(panelAnswer && panelAnswer.text, "the assistant answered");

    const pageAnswer = await readAnswer("page-answer");
    assert(pageAnswer && pageAnswer.text, "the page surface shows the answer too");
    console.log(`  · the panel answer: ${JSON.stringify(panelAnswer)}`);
    console.log(`  · the page answer: ${JSON.stringify(pageAnswer)}`);
    console.log("  · the requests the page made:");
    for (const request of requests) {
      console.log(`      ${request.method} ${request.url}`);
    }

    /* ---- T-21: the answer came from the server ---- */
    console.log("\nT-21 — the answer came from the server");
    assert(panelAnswer.fromServer === "true", "the answer is marked as coming from the server");
    assert(panelAnswer.fallback === "false", "the answer is not a fallback");
    assert(panelAnswer.failed === "false", "the answer is not a failure");
    if (externalApi) {
      /*
       * A REAL backend answered. Its answer is its own, so it is compared with
       * the LOCAL corpus: an answer that is the scripted one would mean the
       * browser fell back instead of reaching the server.
       */
      assert(
        panelAnswer.text && panelAnswer.text !== LOCAL_SCRIPTED_ANSWER,
        `the answer is the real backend's own text (${JSON.stringify(panelAnswer.text)})`,
      );
    } else {
      assert(
        panelAnswer.text === SERVER_ANSWER,
        `the answer is the server's own text (${JSON.stringify(panelAnswer.text)})`,
      );
    }
    assert(
      pageAnswer.fromServer === "true" && pageAnswer.text === panelAnswer.text,
      "the page surface shows the server's answer as well",
    );

    /* ---- T-22: the two surfaces give the same answer ---- */
    console.log("\nT-22 — the floating surface gives the same answer");
    assert(
      pageAnswer.text === panelAnswer.text,
      "the page and the floating panel show the very same answer",
    );
    assert(pageAnswer.fromServer === panelAnswer.fromServer, "and they agree on where it came from");

    /* ---- T-23: the network tab ---- */
    console.log("\nT-23 — the network tab");
    const toMessages = (request) => {
      try {
        return new URL(request.url).pathname === "/api/ai/messages";
      } catch {
        return false;
      }
    };
    const preflights = requests.filter((request) => toMessages(request) && request.method === "OPTIONS");
    const messages = requests.filter((request) => toMessages(request) && request.method !== "OPTIONS");
    assert(
      messages.length === 1,
      `exactly ONE request to /api/ai/messages (there were ${messages.length})`,
    );
    if (preflights.length) {
      console.log(`  · ${preflights.length} CORS preflight(s) — the API is on another origin`);
    }

    const call = messages[0] || { id: "", url: "", method: "", headers: {}, postData: "" };
    /* The headers of the request, and the ones the network layer saw. */
    const seen = extraHeaders.get(call.id) || {};
    const headerNames = [
      ...Object.keys(call.headers || {}),
      ...Object.keys(seen || {}),
    ].map((name) => name.toLowerCase());
    const authorization =
      call.headers?.Authorization ||
      call.headers?.authorization ||
      seen?.Authorization ||
      seen?.authorization ||
      "";
    assert(
      String(authorization).startsWith("Bearer "),
      `the request carries the bearer header (${JSON.stringify(authorization)})`,
    );
    assert(
      !headerNames.some((name) => /api[-_]?key|secret|provider|x-api-key/i.test(name)),
      "the request carries no provider key header",
    );

    /* Nothing in the recorded requests may hold a secret. */
    const requestSecrets = [];
    for (const request of requests) {
      const text = `${request.url}\n${JSON.stringify(request.headers || {})}\n${request.postData || ""}`;
      for (const secret of secretsIn(text)) {
        requestSecrets.push(`${secret.pattern} in ${request.url}`);
      }
    }
    assert(requestSecrets.length === 0, `no provider key in any request (${requestSecrets.join(", ")})`);

    /* Nothing in the page's own globals may hold a secret. */
    const patterns = SECRET_PATTERNS.map((pattern) => ({
      name: pattern.name,
      source: pattern.regex.source,
      flags: pattern.regex.flags,
    }));
    const globalsFound = await evaluate(`(() => {
      const patterns = ${JSON.stringify(patterns)}.map((p) => new RegExp(p.source, p.flags));
      const found = [];
      const scan = (where, text) => {
        if (typeof text !== 'string') return;
        patterns.forEach((regex, index) => {
          const match = regex.exec(text);
          if (match) found.push(where + ': ' + ${JSON.stringify(patterns)}.map((p) => p.name)[index]);
        });
      };
      scan('document.cookie', document.cookie);
      for (let i = 0; i < localStorage.length; i += 1) scan('localStorage', localStorage.getItem(localStorage.key(i)) || '');
      for (let i = 0; i < sessionStorage.length; i += 1) scan('sessionStorage', sessionStorage.getItem(sessionStorage.key(i)) || '');
      scan('location', String(location.href));
      for (const key of Object.keys(window)) {
        if (!/key|secret|token|provider|model|base|config/i.test(key)) continue;
        let value;
        try { value = window[key]; } catch { continue; }
        if (typeof value === 'string') { scan('window.' + key, value); continue; }
        try { scan('window.' + key, JSON.stringify(value)); } catch { /* not printable */ }
      }
      return found;
    })()`);
    assert(
      Array.isArray(globalsFound) && globalsFound.length === 0,
      `no provider key in the page's globals (${JSON.stringify(globalsFound)})`,
    );

    /* And nothing in the code the browser was given may hold a secret. */
    const scripts = requests.filter((request) => request.type === "Script" || /\.js($|\?)/.test(request.url));
    const scriptSecrets = [];
    let scanned = 0;
    for (const script of scripts.slice(0, 200)) {
      try {
        const answer = await fetch(script.url);
        const text = await answer.text();
        scanned += 1;
        for (const secret of secretsIn(text)) {
          scriptSecrets.push(`${secret.pattern} in ${script.url}`);
        }
      } catch {
        /* A script that cannot be read is not a secret we can find. */
      }
    }
    assert(
      scriptSecrets.length === 0,
      `no provider key in the code the browser was given (${scriptSecrets.join(", ")})`,
    );
    console.log(`  · ${scanned} script(s) of the browser were scanned`);

    console.log("\nAll the browser assertions held.");
  } finally {
    if (cdp) {
      try {
        cdp.close();
      } catch {
        /* Already gone. */
      }
    }
    if (chrome) {
      try {
        chrome.child.kill();
        await sleep(500);
        rmSync(chrome.profile, { recursive: true, force: true, maxRetries: 5, retryDelay: 250 });
      } catch (error) {
        console.warn(`  · the Chrome profile could not be removed: ${error.message}`);
      }
    }
    if (host) await host.stop();
  }
}

main().then(
  () => process.exit(0),
  (error) => {
    console.error(`\nFAILED: ${error.message}`);
    process.exit(1);
  },
);
