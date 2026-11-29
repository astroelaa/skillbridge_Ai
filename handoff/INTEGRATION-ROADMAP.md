# The integration roadmap — the order of the landing

**The rule of the whole roadmap:** one writer per file per wave, and the **CORE** flow
wins every collision. The AI must never become a dependency of a CORE flow.

Each step ends at a **checkpoint**. A checkpoint is not "the code is written" — it is
**the acceptance checklist of that step holds** (`ACCEPTANCE-CRITERIA.md`) and **the
owner has reviewed it** (`REVIEW-PLAN.md`). Nothing moves to the next step before that.

---

## The steps at a glance

| # | Step | The checkpoint | The owner reviews |
|---|---|---|---|
| **CP‑0** | The owner's blocking decisions | the decisions are answered and recorded | ✅ **before any code** |
| **CP‑1** | The pure refactor: the one matcher | one matcher, no behaviour change | ✅ |
| **CP‑2** | The backend | the AI package lands and compiles in the project | ✅ |
| **CP‑3** | The frontend | the two surfaces answer through the AI | ✅ |
| **CP‑4** | The tests | the suites run against the real project | ✅ |
| **CP‑5** | The copy and the first real answer | the public copy lands **with** the first real answer | ✅ |
| **CP‑6** | **The final owner gate** | nothing lands without the owner | ✅ **the gate** |

---

## CP‑0 — the owner's decisions, before any code

**What:** the owner answers **B‑1** (the provider), **B‑2** (the exact allowlist),
**B‑3** (the quota and the guests in production), and decides **N‑2** (the moderation
policy), **N‑3** (the durable quota) and **N‑4** (the provider host allowlist).
`OWNER-DECISION-LIST.md` is the list. **N‑1** (the `skillId` discrepancy) is **already
answered** — the contract lists `skillId`, and the code was left as it was.

**Why first:** B‑1 decides whether `OpenAiCompatibleAiProvider` survives or is replaced;
B‑2 decides the shape of the projection; B‑3 decides the 401/403/429 branches. They
change code, so they come before code.

**Alaa does:** nothing but prepare the notes and ask.

**The checkpoint:** every decision has an answer, written down, and the sandbox default
that was replaced is named.

---

## CP‑1 — the pure refactor: extract the ONE matcher

**What:**
1. Create `frontend-app/src/services/aiFallback.js` from the sandbox's `aiFallback.js`
   (the placeholder corpus is **not** the product's copy — the copy lands in CP‑5).
2. Point `AiChatPage.jsx` and `FloatingAiAssistant.jsx` at it.
3. Delete the private `scriptedReply` (`AiChatPage.jsx:666`) and the `scriptedAnswer`
   of `services/api.js:432`.

**Why it is first:** it changes no behaviour, it breaks no QA script, and it creates the
file every later step depends on. It also **lands the real matcher early** — the
prototype had two copies that had already drifted, which is why the two surfaces could
give different answers to the same question.

**Coordination:** after the CORE workstream's W1/W3 edits to `services/api.js`, or in a
commit that touches only the `aiApi` block.

**The checkpoint:** one matcher, no behaviour change, the existing QA still green.

---

## CP‑2 — the backend

**What:**
1. Copy the **20** classes of `api/ai/` into
   `backend/src/main/java/com/skillbridge/backend/api/ai/` — **not** `MockAiProvider`.
2. Write the one new production class: the `AiTopicSource` implementation that reads
   `SkillCatalogReader.catalog()`.
3. Add the `skillbridge.ai.*` block to the real `application.yml`.
4. Set the `SKILLBRIDGE_AI_*` variables in the deployment's environment —
   **`SKILLBRIDGE_AI_PROVIDER` explicitly**, and the key never in a repository, a
   configuration file or a log.
5. Set `java.version` back to **21** in the real `pom.xml` (the package's own pom is
   sandbox-only; the real pom needs no other change).

**The two decisions this step forces:** the moderation hook (N‑2 — the no-op ships only
with that written down) and the quota storage (N‑3 — in memory, or `V42`, which is
reserved).

**The checkpoint:** the project compiles, the AI package is in place, the routes are
served, and the provider is chosen explicitly or the application refuses to start.

---

## CP‑3 — the frontend

**What:**
1. Copy `aiApi.js` and `store/ai.js` into `frontend-app/src/` (`aiFallback.js` already
   landed in CP‑1). **The import paths are already the production ones.**
2. Wire `AiChatPage.jsx` and `FloatingAiAssistant.jsx` to `aiApi.ask(...)` and to
   `useAiStore`, using `integration/ai-surfaces.excerpt.md` for the exact regions.
3. Draw the three kinds of line the way the store names them: `model` → “Model answer”,
   `fallback` → “Scripted answer”, `refusal` → **“No answer”**.
4. Hand the AI client the application's session hooks:
   `createAiApi({ renewAccessToken, onUnauthenticated })`.
5. Replace the two hard-coded topic lists with `GET /api/ai/topics`.
6. Keep the prototype note and the prototype badge.

**Coordination:** C‑3 (the store — a separate `store/ai.js`), C‑1 (`routes.js` and
`AppShell.jsx` — the AI needs the same demo/real gate), C‑5 (`LearnNowPage.jsx` —
cosmetic only).

**The checkpoint:** both surfaces answer through the AI, agree with each other, and a
refusal is never drawn as an answer.

---

## CP‑4 — the tests

**What:**
1. Move the backend scenarios into `backend/src/test/java/.../ai/**`.
2. Move the frontend scenarios into `frontend-app/scripts/tests/ai*.test.mjs`.
3. Extend `frontend-app/scripts/qa/check-chat.mjs` with the browser scenarios.

**The existing assertions must still hold:** `round36`, `round39`, `round16`,
`round18`, and `check-chat.mjs`.

**The checkpoint:** the suites are green **in the project**, and the browser check still
proves exactly one request, with the bearer header and no provider key.

---

## CP‑5 — the copy, in the same release as the first real answer

**Never before.** `OWNER-DECISIONS.md` → C‑1 owns the wording; `LegalPage.jsx` needs
whoever owns the privacy notice.

The FAQ and the legal page currently promise that **nothing is sent anywhere**. That
promise is true today and becomes false the moment a model is called — so it must not
be broken by this step, and it must not be broken *after* it either.

**The checkpoint:** the public copy, the privacy notice and the data handling land
**in the same release** as the first real answer.

---

## CP‑6 — the final owner gate

**What:** the owner reviews the whole integration against
`ACCEPTANCE-CRITERIA.md` §8 (the final checklist), with:

* the diff of every file that changed, against the approved destinations;
* the list of the decisions that were taken during the landing, and who took them;
* the list of the findings that are **still** open (`KNOWN-LIMITATIONS.md`), and the
  owner's decision on each;
* the evidence that **no CORE file, no migration, no `V42`, no credential and no shared
  infrastructure file** was modified.

**Nothing is merged and nothing is deployed before this gate.** The owner merges; Alaa
opens the request.

---

## The waves, at a glance

| Wave | The steps | The files they touch | The rule |
|---|---|---|---|
| 1 | CP‑1 | `AiChatPage.jsx`, `services/api.js`, `services/aiFallback.js` | one writer per file; after W1/W3 |
| 2 | CP‑2 | the new `api/ai/**` package, the real `application.yml` | the CORE does not wait for it |
| 3 | CP‑3 | `services/aiApi.js`, `store/ai.js`, the two surfaces | after C‑1's `routes.js`/`AppShell.jsx` |
| 4 | CP‑4 | the test folders, `check-chat.mjs` | the existing assertions still hold |
| 5 | CP‑5 | `LandingPage.jsx`, `FaqPage.jsx`, `LegalPage.jsx`, `AboutPage.jsx`, `ContactPage.jsx` | **the same release as the first real answer** |
