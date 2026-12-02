# SkillBridge — AI Development Sandbox & Integration Simulator

This sandbox is where the SkillBridge AI feature is written, run, debugged and tested
**before** it is integrated into the real project. It is a development environment, not
a copy of the product.

**What it is not:** it is not a fork of SkillBridge, it is not a second architecture, and
it has no database. It contains the AI code that will be copied into the real project,
compiled against the real project's contract classes, and tested here first.

---

## 1. What is in the box

| Path | What it is |
|---|---|
| `contracts/` | The authoritative request/response/error/allowlist contracts. Code against these. |
| `scenarios/scenarios.json` | The test scenarios T‑1…T‑28, in one file, read by every suite. |
| `fixtures/` | Synthetic data only. Invented members, invented catalogue. |
| `backend-impl/` | **The deliverable.** The Java Spring Boot AI backend. |
| `frontend-impl/` | **The deliverable.** The three frontend AI modules, plus a disposable harness. |
| `vendor` *(inside the two impls)* | Verbatim copies of the real project's contract classes. **Do not edit them.** |
| `integration/` | How the work lands in the real project. |
| `OWNER-DECISIONS.md` | The decisions that are **not yours**. Read this before you design anything. |
| `CONTRACT-MAPPING.md` | Every file you write, and where it goes. |

---

## 2. Run it — the mock provider (no key, no network, no cost)

### The ports, once

| What | Where | Why |
|---|---|---|
| The sandbox backend | `http://localhost:8081` | `server.port` in `backend-impl/src/main/resources/application.yml` |
| The harness (dev server) | `http://localhost:5178` | `frontend-impl/vite.config.js` — the port is fixed (`strictPort`), so the address in this README is always the real one |
| The browser check | a random port | `scripts/qa/check-ai.mjs` serves the built harness on a port the operating system picks |

The backend allows exactly the origins of the harness —
`http://localhost:5178` and `http://127.0.0.1:5178` — and nothing else
(`skillbridge.api.cors-origins` in `application.yml` and `application-sandbox.yml`).
If you move the harness, move the origin with it, or the browser will refuse
the call with a CORS error.

### The steps, in order

```powershell
# 1. the backend — the local double of a provider, no key, no network
cd sandbox-ai\backend-impl
.\run-mock.ps1
```

```powershell
# 2. the harness — in another terminal
cd sandbox-ai\frontend-impl
npm install
npm run dev
```

Then open **`http://localhost:5178`**. The backend answers on
`http://localhost:8081`.

**The `.env` file is optional for the mock.** `run-mock.ps1` forces
`SKILLBRIDGE_AI_PROVIDER=mock` and `SKILLBRIDGE_AI_ENABLED=true` and starts
the application with the profile `sandbox`, which is what switches the
assistant on. A clean copy of this package therefore answers questions
without a `.env` file — the mock provider used to answer `AI006` on a clean
copy, and it does not any more.

The `.env` is where the **limits** live (`SKILLBRIDGE_AI_MAX_*`,
`SKILLBRIDGE_AI_QUOTA_PER_HOUR`), and it is **required** for the real
provider — see §3.

### The rules the backend refuses to break

The backend refuses to start, with a sentence that names the setting, when:

| The setting | What happens |
|---|---|
| `SKILLBRIDGE_AI_PROVIDER` is missing or empty | **The application refuses to start.** There is no default provider. |
| `SKILLBRIDGE_AI_PROVIDER` is neither `real` nor `mock` | **The application refuses to start**, and the message names the value it did not understand. |
| `SKILLBRIDGE_AI_PROVIDER=mock` outside a sandbox, a test or a demo | **The application refuses to start.** The mock is a sandbox tool: it never answers in a production deployment. Set `SKILLBRIDGE_AI_MOCK_ALLOW=true` to allow it deliberately. |
| `SKILLBRIDGE_AI_PROVIDER=real` and no key, or no base url | **The application refuses to start**, and the message names `SKILLBRIDGE_AI_API_KEY` or `SKILLBRIDGE_AI_BASE_URL`. |

There is **never** a fallback from one provider to another: a provider that
fails is `AI005` (502), and the answer is not taken from the mock. The FastAPI
service's explicitly configured Gemini/Groq fallback is separate; safety blocks
never trigger it.

### Run the tests

```powershell
cd sandbox-ai\backend-impl
mvn -q test

cd ..\frontend-impl
npm test
```

### Run the browser check (optional)

```powershell
cd sandbox-ai\frontend-impl
npm run qa
```

It drives headless Chrome, asks a question, and asserts that the browser made **exactly
one** request to `/api/ai/messages`, with the bearer header and **no provider key**.

By default it answers from its own stub of the API, on the same origin as the harness.
To check against a **running backend** instead, name it:

```powershell
$env:SB_QA_API_BASE = "http://localhost:8081/api"
npm run qa
```

The check then proxies `/api` to that backend, so the browser's request is a real one,
with its real bearer header, and it reaches the real server — while the browser still
sees one same-origin request, exactly as the product does.

---

## 3. Run it — the real provider (your own key, on your own machine)

The sandbox has **two provider modes**. The mock one is the default of the
scripts and needs nothing. The real one lets you test your actual
implementation against an actual model.

**The order matters: the file comes before the script.**

```powershell
# 1. create the file from the template — .env is gitignored, never commit it, never share it
cd sandbox-ai
copy .env.example .env

# 2. edit it and put YOUR key in it
notepad .env
```

```properties
SKILLBRIDGE_AI_ENABLED=true
SKILLBRIDGE_AI_PROVIDER=real
SKILLBRIDGE_AI_API_KEY=<your own key>
SKILLBRIDGE_AI_BASE_URL=https://api.openai.com/v1
SKILLBRIDGE_AI_MODEL=<a model you have access to>
```

```powershell
# 3. start it
cd backend-impl
.\run-real.ps1
```

`run-real.ps1` loads `.env` into the process environment and starts the app with the
real provider. On Linux/macOS use `./run-real.sh`.

### The rules of the key

1. The key is read **by the server only**, from the environment.
2. It is **never** in `application.yml`, never in a source file, never in this pack.
3. It is **never** in the browser: the browser only ever calls `/api/ai/messages`.
4. It is **never** logged — not in full, not in part, not in an error message.
5. It is never one of the real project's credentials. This sandbox has no OIDC token,
   no session secret and no database URL.

### What happens when the real provider is misconfigured

**The application refuses to start.** With `provider=real` and no key, you get a clear
message naming the missing key — and nothing else happens. There is **no** automatic
fallback from the real provider to the mock provider, ever: not at startup, not at
runtime, not on a timeout. A silent downgrade would hide a broken deployment behind a
working screen.

The same is true in the other direction: the mock provider is **not** a default. It is
only ever chosen on purpose, and only in a sandbox, a test or a demo.

### A free way to see the failure path

Point `SKILLBRIDGE_AI_BASE_URL` at an unreachable host and restart. The answer becomes
a **labelled fallback** and the server log says `AI005`. You pay nothing.

---

## 3.1 The authentication flow, exactly

The AI uses the project's own shared session code — `httpClient.js` and
`authSession.js` are **verbatim copies** of the real project's modules — and it adds
no second authentication path of its own.

**The request.** The browser reads the access token from the session and sends it as
`Authorization: Bearer <token>` on `POST /api/ai/messages`. There is no token, no
cookie and no provider key in the browser except that one.

**A 401 (AI002).** This is what happens, in this order:

| Step | What happens | How many times |
|## 3.2 FastAPI conversational agent

The internal FastAPI service uses one shared agent core for the layered tutor
endpoint (`/api/ai/learning-support`) and the additive chat endpoint
(`/api/ai/messages`). It is stateless: the backend supplies the conversation
history, optional memory and catalogue context with each chat request. The
proposed chat shape is isolated in `ai-service/app/schemas.py`; it does not
change the existing tutor request or response fields.
The backend may supply up to 10 short memory items using the allowlisted keys
`level`, `goals`, `interests`, `preferred_language`, and `completed_courses`.
The response can include up to 3 `memoryProposals` using those same keys. The
service filters memory by key and never stores it; the backend should save a
proposal only after the student confirms it. No memory table or migration is
created by the AI service.

Configure the provider in `ai-service/.env` using `ai-service/.env.example`.
Groq is the default primary provider and Gemini the default fallback. Set
`GROQ_MODEL` to choose the Groq model; its default is
`openai/gpt-oss-120b`. This replaces the retired `llama-3.3-70b-versatile`
model. Chat requests use the Groq integration's lowest reasoning effort
(`low`). Provider fallback is attempted at most once and only for rate limits,
timeouts or 5xx failures; safety blocks never trigger fallback. Chat always
replies in English. `AI_SCOPE=technical` (the default) limits chat to technical
learning tracks, including programming languages and frameworks such as React,
software engineering, testing, data, and AI. `AI_SCOPE=platform` constrains chat
to SkillBridge learning and platform topics; `AI_SCOPE=general` allows any topic.

Groq currently lists `openai/gpt-oss-120b` as supporting strict JSON Schema
outputs and tool use ([model documentation](https://console.groq.com/docs/model/openai/gpt-oss-120b),
[structured outputs](https://console.groq.com/docs/structured-outputs)). Groq
does not support tool use and structured outputs in the same completion. If a
tool loop is enabled, the service uses tool-calling completions for up to two
rounds, then a separate structured-output completion for the final
schema-validated answer.

The chat tool loop is disabled by default (`AI_TOOLS_ENABLED=false`) and can
call `search_catalogue(query, limit)` or `get_course(id)`. Without a backend
URL, tools search only the catalogue context supplied in that request. When
`BACKEND_CATALOGUE_URL` is set, it is treated as the base URL for the proposed
read-only internal contract: `POST /search` with `{ "query": "...", "limit": 5 }`
returns `{ "matches": [{ "id", "name", "content" }] }`, and
`GET /courses/{id}` returns `{ "course": { "id", "name", "content" } }`.
Requests use the `X-SkillBridge-AI-Key` header with `AI_INTERNAL_KEY`. The
tool rounds are capped at two and `AI_SEARCH_CATALOGUE_TIMEOUT_SECONDS` and
`AI_GET_COURSE_TIMEOUT_SECONDS` set independent per-call timeouts. The
current Spring API has no matching search/detail routes yet; leave the URL
unset until Ahmed implements or confirms this contract. The existing public
`GET /api/ai/topics` endpoint returns topic names only and is not used as a
course search substitute.

Run the mock-only AI evaluation set with
`python -m pytest ai-service\tests\eval -q`. It contains 24 scripted technical
learning cases, including an Arabic-input/English-output check, and reports
pass rates by category. Provider calls and catalogue retrieval are mocked; this
checks service behavior, not live model answer quality.

|---|---|---|
| 1 | The call comes back 401 | — |
| 2 | `renewAccessToken()` is asked for a fresh token — **only if the application gave the AI client such a function** | once |
| 3 | The call is retried with the fresh token — **only if a fresh token was actually handed back** | once |
| 4 | The token is cleared and `onUnauthenticated({ code, path })` is called | once |
| 5 | The line is drawn as **“No answer”** with the code `AI002`. **Never** a scripted fallback. | — |

There is **no loop**: a call that is refused twice is a failure, and the request is
never sent a third time. There is **no silent fallback**: an expired session is
reported, never answered around.

**In the sandbox harness** the client is built **without** `renewAccessToken` and
**with** `onUnauthenticated` (the harness routes to `/login`). So a 401 there is:
one call, one refusal, one message — and no retry at all. That is the honest
default: the sandbox has no session to renew.

**In the real project** the application passes its own refresh function to
`createAiApi({ renewAccessToken, onUnauthenticated })`. The AI module then renews
once and retries once; the real session code stays the only place a token is
refreshed.

## 3.2 Provider safety controls

The FastAPI AI service relies on the selected provider's safety controls for both
incoming questions and generated answers. Gemini requests enable its harassment,
hate speech, sexually explicit, dangerous content and jailbreak filters at the
medium-and-higher threshold. Groq uses its `openai/gpt-oss-safeguard-20b` model
to assess the question before generation and the structured answer before return.

A provider safety block returns a fixed, polite English refusal using the existing
response schema. Safety blocks do not trigger provider fallback. The Spring backend consumes the caller's existing hourly quota
before contacting FastAPI, so a safety refusal still counts toward that quota.
Safety-block event logs contain only the provider and normalized category, never
user text. These controls are provided by the configured model vendor; they are
not an independent moderation service or a guarantee that every unsafe response
will be blocked.

---

## 4. The rules of this sandbox

- **The AI creates no CORE state.** No session, no request, no payment, no notification,
  no conversation row. It reads and it answers.
- **The AI reads only the calling member's own rows**, through the shared
  `DatabaseFunctionGateway` and the shared `ApiFunction` allowlist, and only the fields
  the allowlist names. It reads **no profile at all** — no first name, no e-mail.
- **A context selector is a request for a category, never data.** The server resolves it
  from the token. Anything the client injects is ignored.
- **Nothing sensitive is logged.** Not the question, not the topic, not the prompt, not
  the assembled context, not the answer, not the key. The log carries the request id,
  the outcome, the provider, the model, the latency and sizes.
- **The provider is reached from the server, never from the browser.**
- **The provider is chosen, never defaulted.** `SKILLBRIDGE_AI_PROVIDER` must be
  `real` or `mock`; a missing or unknown value stops the application at start-up.
  The mock is a sandbox tool and is refused outside a sandbox, a test or a demo.
- **There is no fallback between providers.** A provider that fails is `AI005`, and no
  part of that answer comes from the mock.
- **Three kinds of answer, told apart.** A model answer, a scripted fallback and a
  refusal are three different lines in the conversation, and the refusal is drawn as
  **“No answer”** — never as a model answer.
- **The quota is enforced server-side.** A client-side counter is a courtesy, never a limit.
- **Stateless.** There is no `sessionId` in the request and none in the response.

---

## 5. What the sandbox proves, and what it cannot

**Proven here** — the contracts, the error codes and their statuses, the privacy
boundary (on a captured outbound payload), the quota, the fallback labelling, the auth
flow, the provider timeout, the misconfiguration behaviour, the no-logging rule, and the
fact that your code compiles against the real contract classes.

**Not proven here, and needing integration verification later** — the real database
(there is none here), the real tokens and their real refusals, the real deployment's
CORS and origins, the real `SkillCatalogReader` that the topics will read in production,
the real Spring `RestClient` against the chosen provider's actual API, and the two
existing surface files (`AiChatPage.jsx`, `FloatingAiAssistant.jsx`) that you do not
receive and that must be wired by hand. `integration/` says exactly how.

---

## 6. Where to look first

1. `OWNER-DECISIONS.md` — the decisions that are not yours.
2. `contracts/ai-messages.contract.json` — what the route accepts and answers.
3. `contracts/db-context-allowlist.json` — what may be read, and what may never be.
4. `scenarios/scenarios.json` — what "correct" means, as assertions.
5. `CONTRACT-MAPPING.md` — where your files go.
