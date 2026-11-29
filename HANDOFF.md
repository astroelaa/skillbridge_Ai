# The handoff — what you get, what you own, what you must not touch

## What you get

| Block | Where | What it is |
|---|---|---|
| The contracts | `contracts/` | The request/response shapes, the error codes and their client behaviour, the context allowlist, the provider adapter contract. **This is what you code against.** |
| The scenarios | `scenarios/scenarios.json` | T‑1…T‑34. The backend suite, the frontend suite and the browser script all read this one file. |
| The fixtures | `fixtures/` | Synthetic catalogue and synthetic members. Invented. No real person, no real project data. |
| The backend | `backend-impl/` | The Spring Boot AI backend — the code that will be copied into production. |
| The frontend | `frontend-impl/` | The three AI modules — the code that will be copied into production — plus a **disposable** harness. |
| The contract surface | inside the two impls | Verbatim copies of the real project's shared classes and modules. **Do not edit them.** |
| The integration map | `CONTRACT-MAPPING.md`, `integration/` | Where every file goes, and the order of the landing. |
| The owner decisions | `OWNER-DECISIONS.md` | What you must **not** decide, and the safe default that stands until the owner decides. |

## What you own

- `backend-impl/src/main/java/com/skillbridge/backend/api/ai/**` — the AI backend.
- `frontend-impl/src/services/aiFallback.js`, `src/services/aiApi.js`, `src/store/ai.js` — the AI frontend.
- The tests that prove them.

## What you must not touch

| | Why |
|---|---|
| The vendored contract files (10 Java classes, 4 JS modules) | They are the real project's classes. Editing them makes your sandbox compile against something production does not have. |
| `OWNER-DECISIONS.md` | It is the owner's document. Read it; do not edit it. |
| Anything outside `sandbox-ai/` | The real project is not yours. |

## The three rules that matter most

1. **The AI is read-only.** It reads the caller's own rows and answers. It creates no
   session, no request, no payment, no notification, no conversation row.
2. **Only the calling member's data, and only the allowlisted fields.** No profile at
   all — not even a first name. The other member's data never travels. The ledger, the
   disputes and the moderation records never travel.
3. **The provider is the server's business.** The browser calls `/api/ai/messages` and
   nothing else. The key lives in the server's environment and goes nowhere near a
   browser.

## The provider is chosen, never defaulted

| The setting | What the server does |
|---|---|
| `SKILLBRIDGE_AI_PROVIDER` missing or empty | Refuses to start, naming the setting. |
| `SKILLBRIDGE_AI_PROVIDER` unknown | Refuses to start, naming the value. |
| `=mock` outside a sandbox/test/demo | Refuses to start. The mock is a sandbox tool. |
| `=mock` in a sandbox/test/demo | The local double answers. Deterministic, offline, free. |
| `=real` without a key or a base url | Refuses to start, naming the missing setting. |
| `=real` and the provider fails | `AI005` (502). **Never** answered from the mock. |

The mock provider lives in the AI package but it is **not** part of what is copied
into production — see `CONTRACT-MAPPING.md`, which says so file by file.

## The authentication flow — no second path

The AI uses the project's own `httpClient.js` and `authSession.js` (verbatim copies)
and adds no authentication of its own.

* The request carries `Authorization: Bearer <token>` and nothing else.
* A **401** asks `renewAccessToken()` for a fresh token — **once**, and only if the
  application gave the AI client such a function — and retries **once**. A call that
  is refused twice is a failure; there is no loop and no third request.
* When no renewal can repair the call, the token is cleared, `onUnauthenticated` is
  called **once**, and the line is drawn as **“No answer”** with the code `AI002`.
* A 401 **never** falls back to the scripted corpus. An expired session is reported,
  not answered around.
* In the sandbox harness there is no `renewAccessToken` and there is an
  `onUnauthenticated` (it routes to `/login`): one call, one refusal, one message.

## Three kinds of answer

| The line | When | How it is drawn |
|---|---|---|
| **Model answer** | The server reached the provider | “Model answer”, with the model identifier |
| **Scripted answer** | The browser answered from the placeholder corpus (demo, guest, quota, provider down, disabled) | “Scripted answer”, with no model identifier |
| **No answer** | The server refused (AI001/AI002/AI003/AI005/AI007) | “No answer”, as a failed line — never as an answer |

The kind is on the line itself (`message.kind`: `model`, `fallback`, `refusal`), so
every surface draws the four kinds the same way.

## What you will *not* get, and why it is not needed

| Not included | Why you do not need it |
|---|---|
| The SkillBridge repository | Every contract you depend on is in `contracts/` and in the vendored files. The rest is business logic your feature must not touch. |
| The protected database, its configuration and its credentials | The sandbox has no database at all — the PostgreSQL driver is not even on its classpath. Your context builder is written against `DatabaseFunctionGateway`, and the sandbox substitutes a data double that answers with the same shapes. |
| `.env.local`, the OIDC and session secrets | They belong to the real deployment. The sandbox has synthetic tokens of its own. |
| The admin, dispute and moderation code | The AI inherits no administrative capability. Those functions are simulated as hard failures so that a violation is a failing test. |
| Real member data | Only invented fixtures. |
| The two existing surface files (`AiChatPage.jsx`, `FloatingAiAssistant.jsx`) | You develop the modules against them, and `integration/ai-surfaces.excerpt.md` gives you their AI-relevant regions so you can write the wiring against real code. The wiring itself is applied when the work lands. |
| The real scripted-answer text | It is the product's copy, and it changes when a model becomes reachable. You get a **placeholder corpus** with the same behaviour and the same interface. |

## How to know you are done

1. `mvn -q test` in `backend-impl` is green.
2. `npm test` in `frontend-impl` is green.
3. `npm run qa` in `frontend-impl` is green (or skipped with a clear "no Chrome").
4. You can start the mock provider, ask a question, and see a labelled answer.
5. You can start the real provider with **your** key and see a real model's answer.
6. You can make the provider fail, the quota run out, the account be suspended, and the
   assistant be disabled, and each case behaves exactly as `contracts/ai-errors.json` says.
7. You can remove `SKILLBRIDGE_AI_PROVIDER` and watch the server refuse to start with a
   message that names the setting — and you can set it to `mock` in a deployment that is
   not a sandbox and watch it refuse to start too.
8. Every file you wrote appears in `CONTRACT-MAPPING.md` with a destination.
9. You can answer the question in `OWNER-DECISIONS.md`: *which of these decisions are
   yours, and which are the owner's?*
