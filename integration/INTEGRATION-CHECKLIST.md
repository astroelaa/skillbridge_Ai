# The integration checklist — how this work lands in SkillBridge

This is the order of the landing. **The AI must never become a dependency of a CORE
flow**: if an AI change blocks a CORE flow, the CORE flow wins and the AI changes.

The rule throughout: **one writer per file per wave.**

---

## Step 0 — before anything lands: the four blocking decisions

`OWNER-DECISIONS.md` §B lists them. B‑1 (the provider), B‑2 (the exact allowlist) and
B‑3 (the quota and guest policy in production) must be answered before the AI code is
finished. The sandbox has safe defaults for all three, so the sandbox can be built
first — but the code is not *finished* until they are answered.

## Step 1 — the pure refactor (A‑1 in the specification)

**Extract the one scripted matcher.** The prototype has two divergent copies —
`AiChatPage.jsx:666-690` and `services/api.js:432-447` — and the same question gets
different answers depending on which surface asked.

- Create `frontend-app/src/services/aiFallback.js` from `aiFallback.js` in the sandbox.
- Point `AiChatPage.jsx` and `FloatingAiAssistant.jsx` at it.
- Delete the private `scriptedReply` and the `scriptedAnswer` of `services/api.js`.

**This step changes no behaviour and breaks no QA script.** It is worth landing on its
own. It also creates the file the rest of the work depends on.

**Coordination:** C‑4 — do it after the CORE workstream's W1/W3 edits to
`services/api.js`, or in a commit that touches only the `aiApi` block (lines 373‑447).

## Step 2 — the backend

- Copy `backend-impl/src/main/java/com/skillbridge/backend/api/ai/**` into
  `backend/src/main/java/com/skillbridge/backend/api/ai/` — **except `MockAiProvider.java`**,
  which is a sandbox and test tool and is never copied.
- Add **one** production class: the `AiTopicSource` implementation that reads
  `SkillCatalogReader.catalog()`. The interface already exists in the AI package.
- Add the `skillbridge.ai.*` block to `backend/src/main/resources/application.yml`.
- Add the `SKILLBRIDGE_AI_*` variables to the deployment's environment. **The key never
  goes into a repository, a configuration file or a log.**

### The provider is chosen, never defaulted

`AiProviderGuard` (copied with the package) refuses to start the application when:

| The setting | What happens |
|---|---|
| `SKILLBRIDGE_AI_PROVIDER` is missing or empty | the application refuses to start, naming the setting |
| it is neither `real` nor `mock` | the application refuses to start, naming the value |
| it is `mock` outside a sandbox/test/demo | the application refuses to start — the mock is a sandbox tool |
| it is `real` and the key or the base url is missing | the adapter refuses to start, naming the missing setting |

**The deployment must therefore set `SKILLBRIDGE_AI_PROVIDER` explicitly.** There is no
default provider, and a production deployment that asks for `mock` gets a start-up
failure rather than a scripted answer.

### The moderation hook

`NoOpModerationHook` is copied with the package so that the application starts, and it
**provides no moderation at all**. A deployment that keeps it has an **unmoderated**
assistant. Replace it with a real policy — or record, in writing, that the assistant is
deliberately unmoderated. Nothing in this project may be described as moderated while
the no-op is in place.

**Coordination:** C‑2 — `SqlStateMapper` is **not** touched by this step, so there is no
collision with the CORE workstream's W5. If a future decision changes that, W5 goes
first, one writer at a time.

**The database is not touched by this step.** The stateless route needs no migration, no
new function and no grant. `V42` stays reserved and unused.

## Step 3 — the frontend

- Copy `aiFallback.js` (already created in step 1), `aiApi.js` and `store/ai.js` into
  `frontend-app/src/`.
- The imports in `aiApi.js` are already the production ones: `./httpClient.js`,
  `./authSession.js`, `./demoMode.js`. **No import changes.**
- Wire `AiChatPage.jsx` and `FloatingAiAssistant.jsx` to `aiApi.ask(...)` and to
  `useAiStore`. Use `integration/ai-surfaces.excerpt.md` for the exact regions.
- Draw the three kinds of line the way the store names them: `model` → “Model answer”,
  `fallback` → “Scripted answer”, `refusal` → **“No answer”**. The kind is on the line
  itself (`message.kind`), so a surface never has to guess it.
- Hand the AI client the application's own session hooks:
  `createAiApi({ renewAccessToken, onUnauthenticated })`. Without `renewAccessToken`
  there is no renewal and no retry, and a 401 is simply reported — which is the honest
  default for the sandbox, but not for a product that has a session to refresh.
- Keep the prototype note and the prototype badge. They stay until a model is really
  reachable.
- Replace the two hard-coded topic lists with `GET /api/ai/topics`.

**Coordination:** C‑3 (the store — decided: a separate `store/ai.js`), C‑1 (`routes.js`
and `AppShell.jsx` — the AI needs the same demo/Real gate; sequence after W1),
C‑5 (`LearnNowPage.jsx` — cosmetic only; make it after W3).

## Step 4 — the QA extension

- Move the backend scenarios into `backend/src/test/java/.../ai/**`.
- Move the frontend scenarios into `frontend-app/scripts/tests/ai*.test.mjs`.
- Extend `frontend-app/scripts/qa/check-chat.mjs` with the browser scenarios.

**The existing assertions must still hold:** `round36`, `round39`, `round16`, `round18`,
and `check-chat.mjs`.

## Step 5 — the copy, in the same release as the first real answer

Never before. `OWNER-DECISIONS.md` §C‑1 owns the wording; `LegalPage.jsx` needs whoever
owns the privacy notice. The FAQ and the legal page currently promise that nothing is
sent anywhere — that promise becomes false the moment a model is called, so it must not
be broken by this step.

---

## What must be verified after the landing (and cannot be verified in the sandbox)

| # | Check | Why the sandbox cannot answer it |
|---|---|---|
| 1 | The context builder reads the **real** `sb_get_my_skills`, `sb_list_my_requests`, `sb_list_my_sessions` and `sb_get_my_wallet`, and the projection drops the same fields it drops in the sandbox | The sandbox substitutes a data double that answers with the same shapes. The real functions' exact field names must be confirmed. |
| 2 | A real suspended account is refused with `AI003` | The sandbox raises the same SQLSTATE (`SB062`) from its double; the real database raises it from `sb_require_actor`. |
| 3 | A real invalid token is refused with `AI002` | The sandbox raises `SB079`; the real database raises its token states. |
| 4 | The real quota subject: the owner decides between the token hash (the sandbox default) and a durable per-member counter | Only the owner can decide the production storage. |
| 5 | The real provider's API shape, its latency, its cost and its data-processing terms | The provider is the owner's decision (B‑1). |
| 6 | The topics read from the real `SkillCatalogReader` | The sandbox reads a fixture. |
| 7 | The real deployment's CORS origins, the real `BearerTokens` path and the real token refresh | The sandbox uses the vendored classes with synthetic tokens. |
| 8 | The two surface files compile and behave | They are not in the sandbox. |

## The ordering rule, restated

> The AI feature must not become a dependency of a CORE flow. The assistant is an
> optional fallback; the CORE remediation does not touch it. If the two ever collide, the
> CORE flow wins and the AI changes.
