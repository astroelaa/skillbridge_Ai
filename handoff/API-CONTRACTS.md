# The AI API — the exact contracts

These are the three routes, the seven codes, the order of the checks and the auth flow.
The machine-readable truth is in `contracts/`; this is the readable view of it.

**The base path is the project's own:** every route below is served under
`skillbridge.api.prefix` (default `/api`). **The envelope of every failure is the
project's one envelope** (`ApiException` → `ApiExceptionHandler` → `ApiErrorResponse`).

---

## 1. `POST /api/ai/messages`

**Auth:** `Authorization: Bearer <access token>` — the same token the rest of the
product uses. A missing or invalid token is `AI002` / 401.

### Request

```json
{
  "question": "What am I working on?",
  "topic": "React",
  "context": { "skills": true, "requests": true, "sessions": true, "wallet": true }
}
```

| Field | Required | Rules |
|---|---|---|
| `question` | yes | 1…2000 characters, measured **after trimming**. Blank or missing → `AI001`/400. Too long → `AI001`/400. Never logged, never stored. |
| `topic` | no | free text, ≤ 120 characters. Longer → `AI001`/400. |
| `context` | no | **a request for a CATEGORY, never data.** Only `skills`, `requests`, `sessions`, `wallet` are accepted. An unknown key is ignored, and **every value inside an allowed key is ignored** — the server resolves the category from the caller's own rows. |
| `sessionId` | **never** | Stateless v1. A request that carries one has the field ignored. |

### Response — 200

```json
{
  "answer": "…",
  "topic": "React",
  "fallbackUsed": false,
  "model": "the-model-identifier",
  "requestId": "the server's correlation id",
  "sources": ["skills", "requests"]
}
```

| Field | Notes |
|---|---|
| `answer` | the text to render |
| `fallbackUsed` | **always `false` in a server answer.** The server never answers with the fallback; the *client* falls back and labels it. |
| `model` | the identifier of the model that answered, or `null` when there is none |
| `requestId` | the **server's** id, for the logs. Never the caller's. |
| `sources` | which categories of the caller's own data were in the context |

**There is no `sessionId` in the response either.**

### The order of the checks — it is the contract's

1. the body is readable and the question is well formed → `AI001`
2. the bearer token is present and well formed → `AI002`
3. the token resolves to a caller, and the account is active → `AI002` / `AI003`
4. the caller is inside the hourly quota → `AI004`
5. the assistant is enabled in this deployment → `AI006`
6. the provider is called → 200, or `AI005`

The order matters: a caller over the quota must not cost a provider call, and a
deployment with the assistant switched off must not answer anybody.

### Side effects

**None.** The AI creates no session, no request, no payment, no notification and no
conversation row. It reads and it answers.

---

## 2. `GET /api/ai/status`

**Auth:** required — the quota is per caller, so the status is about a caller. A caller
without a token gets `AI002` / 401.

```json
{ "enabled": true, "model": "…", "remainingThisHour": 19, "fallbackAvailable": true }
```

It **must never** contain: the api key (in any form), the provider base url, the
provider's account or organisation identifier, any member data.

---

## 3. `GET /api/ai/topics`

**Auth:** not required — the topics come from the **public** skills catalogue. A token,
when present, is ignored.

```json
{ "topics": ["Sailing", "Bread baking"] }
```

The topics are **not** hard-coded: they are derived from the catalogue the product
already reads (`SkillCatalogReader.catalog()`), which is why the two hard-coded lists of
the prototype are replaced.

---

## 4. The seven codes

| Code | Status | Meaning | The client must | The provider is called |
|---|---|---|---|---|
| `AI001` | 400 | the question is blank or too long | show the message; **do not retry** | no |
| `AI002` | 401 | no token, or the token is not valid | clear the token, route to `/login`; **NEVER fall back silently** | no |
| `AI003` | 403 | the caller's account is not active | show the notice; **the assistant must not answer** | no |
| `AI004` | 429 | the hourly quota is used up | show "try later"; a **local** fallback may answer | no |
| `AI005` | 502 | the provider failed, timed out, or answered with something unreadable | fall back to the scripted matcher **and label it** | yes |
| `AI006` | 503 | the assistant is disabled in this deployment | fall back; label it | no |
| `AI007` | 500 | anything else | fall back; label it; report the `requestId` | no |

**Forbidden in any failure:** a code of the shared guard (`MISSING_AUTHORIZATION_HEADER`,
`MALFORMED_AUTHORIZATION_HEADER`) and any raw database code (`SB062`, `SB079`).

`SqlStateMapper` is **not** involved and **not** modified: the `AI*` codes are
application codes and travel through `ApiException`.

---

## 5. The authentication flow — one renewal, one retry

| Step | What happens | How many times |
|---|---|---|
| 1 | the call comes back 401 | — |
| 2 | `renewAccessToken()` is asked for a fresh token — **only if the application gave the AI client such a function** | once |
| 3 | the call is retried with the fresh token — **only if a token was handed back** | once |
| 4 | the token is cleared, `onUnauthenticated({ code, path })` is called | once |
| 5 | the line is drawn as **“No answer”** with the code `AI002` | — |

* **No loop.** A call refused twice is a failure; the request is never sent a third time.
* **No silent fallback.** An expired session is reported, never answered around.
* In the **sandbox harness** there is no `renewAccessToken` and there is an
  `onUnauthenticated` (it routes to `/login`): one call, one refusal, one message.
* In the **real project** you pass your own refresh function:
  `createAiApi({ renewAccessToken, onUnauthenticated })`.

---

## 6. The three kinds of line in the conversation

The store carries the kind on the line itself (`message.kind`), so a surface never
guesses:

| `kind` | When | The surface draws |
|---|---|---|
| `model` | the server reached the provider | “Model answer”, with the model identifier |
| `fallback` | the browser answered from the placeholder corpus (demo, guest, quota, provider down, disabled) | “Scripted answer”, with **no** model identifier |
| `refusal` | the server refused (`AI001`, `AI002`, `AI003`, `AI005`, `AI007`) | **“No answer”**, as a failed line — **never** as a model answer |

---

## 7. The provider seam — the one thing that may be replaced

```java
ProviderAnswer ask(String systemPrompt, String userPrompt, List<ContextBlock> context)
```

* `MockAiProvider` — **sandbox and test only.** It is not copied into the project.
* `OpenAiCompatibleAiProvider` — the adapter used for testing against a real endpoint.
  It is **not** a provider decision: if the owner picks a provider with another shape,
  **this one class is replaced** and nothing else changes.

The provider is reached **from the server only**. The browser only ever calls
`/api/ai/messages`.

### The configuration — server-side only

`skillbridge.<area>.<key>` → `SKILLBRIDGE_<AREA>_<KEY>`, the project's own pattern.

| Key | Default | Note |
|---|---|---|
| `SKILLBRIDGE_AI_ENABLED` | `false` | the assistant is off unless a deployment turns it on |
| `SKILLBRIDGE_AI_PROVIDER` | **empty — not chosen** | `real` or `mock`. **Missing or unknown ⇒ the application refuses to start.** The mock is a sandbox tool and is refused outside a sandbox/test/demo |
| `SKILLBRIDGE_AI_MODEL` | `""` | the identifier of the model |
| `SKILLBRIDGE_AI_BASE_URL` | `""` | the address of the provider — the environment only |
| `SKILLBRIDGE_AI_API_KEY` | `""` | **the environment only.** Never in a configuration file, never in a source file, never in the pack, never in the browser |
| `SKILLBRIDGE_AI_CONNECT_TIMEOUT_MS` | `5000` | |
| `SKILLBRIDGE_AI_READ_TIMEOUT_MS` | `20000` | |
| `SKILLBRIDGE_AI_MAX_RESPONSE_BYTES` | `262144` | a larger body is **refused**, not read into memory |
| `SKILLBRIDGE_AI_MAX_ANSWER_CHARS` | `8000` | the answer is cut to this |
| `SKILLBRIDGE_AI_QUOTA_PER_HOUR` | `20` | |
| `SKILLBRIDGE_AI_MAX_QUESTION_LENGTH` | `2000` | |
| `SKILLBRIDGE_AI_MAX_CONTEXT_MESSAGES` | `12` | |
| `SKILLBRIDGE_AI_MAX_CONTEXT_CHARS` | `4000` | |

**A misconfiguration never falls back.** With `provider=real` and no key or no base url,
the application **refuses to start** with a message that names the missing setting. At
runtime a provider failure is an honest `AI005` — never an answer from the mock.

## 8. What is logged

The AI layer logs: the `requestId`, the outcome, the provider name, the model, the
latency, and **sizes** (the number of characters of the question and of the context).

It **never** logs: the question, the topic text, the prompt, the assembled context, the
answer text, a token, or any part of a key.
