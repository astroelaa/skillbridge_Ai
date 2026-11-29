# The acceptance criteria — what must hold at every checkpoint

Every checkpoint has a checklist. A checkpoint is **passed** when every line of its
checklist holds **and** the owner has reviewed it (`REVIEW-PLAN.md`).

A line that cannot be verified is **not** a passed line: write it down as an open item
and hand it to the owner.

---

## CP‑0 — the owner's decisions

| # | Criterion | How it is checked |
|---|---|---|
| 0.1 | B‑1 (the provider) has an answer | the decision is written down, with the date and who decided it |
| 0.2 | B‑2 (the exact allowlist) has an answer | the answer is a field list, and it matches `AiContextBuilder`'s constants |
| 0.3 | B‑3 (the quota and the guests) has an answer | the answer names the storage and the guest policy |
| 0.4 | N‑1 (the `skillId` discrepancy) is decided | either the contract gained `skillId`, or the code dropped it — **one line, one file**, and the other was updated to match |
| 0.5 | N‑2 (the moderation) is decided | either a policy class exists, or there is a written statement that the assistant is unmoderated |
| 0.6 | N‑3 (the durable quota) is decided | either a plan for a durable counter (and `V42` stays reserved until the owner says otherwise), or a written acceptance that a restart clears the counters |
| 0.7 | N‑4 (the provider host) is decided | either an allowlist exists, or the owner accepts the current behaviour in writing |
| 0.8 | No decision was resolved in the code by Alaa | every decision that travelled is in the notes, not in a silent change |

**0.4 is met** — the owner's decision **N‑1** was taken before the handoff: the
**contract** gained `skillId` (`contracts/db-context-allowlist.json`, the skills
section) and the code projection stayed as it was. `KNOWN-LIMITATIONS.md` §1.9 states
the decision, the reason it is safe and how it was verified.

---

## CP‑1 — the one matcher

| # | Criterion | How it is checked |
|---|---|---|
| 1.1 | `frontend-app/src/services/aiFallback.js` exists and exports **exactly one** function | the frontend test "there is ONE matcher" holds |
| 1.2 | `scriptedReply` is gone from `AiChatPage.jsx` | `grep scriptedReply` returns nothing |
| 1.3 | `scriptedAnswer` is gone from `services/api.js` | `grep scriptedAnswer` returns nothing |
| 1.4 | Both surfaces import the one matcher | both files import from `services/aiFallback` |
| 1.5 | **No behaviour changed** | the existing QA scripts still pass, unchanged |
| 1.6 | The product's real scripted copy was **not** taken from the sandbox | the sandbox's placeholder corpus is not what shipped |

---

## CP‑2 — the backend

| # | Criterion | How it is checked |
|---|---|---|
| 2.1 | The **20** classes are in `backend/src/main/java/com/skillbridge/backend/api/ai/` | the tree matches `INTEGRATION-DESTINATIONS.md` |
| 2.2 | `MockAiProvider` is **not** among them | `grep -r MockAiProvider backend/src/main/java` returns nothing |
| 2.3 | The real `pom.xml` has **no new dependency** | the diff of `pom.xml` shows only `java.version` |
| 2.4 | `SqlStateMapper` is **unchanged** | `git diff --stat` shows no change to it |
| 2.5 | `java.version` is **21** | the property in the real pom |
| 2.6 | The project compiles | `mvn -q -DskipTests package` is green |
| 2.7 | The real functions return the **expected field names** | for each of the four functions, the fields the projection reads exist in the real answer — **the most likely surprise of the whole landing** |
| 2.8 | A suspended account is refused with `AI003` | against the real database: `SB062` → `AI003` |
| 2.9 | An invalid token is refused with `AI002` | against the real database: the token states → `AI002` |
| 2.10 | The AI route is served under the project's own prefix | `POST /api/ai/messages` answers, and nothing else was added to the routing |
| 2.11 | `SKILLBRIDGE_AI_PROVIDER` is set **explicitly** in the environment | the deployment's environment; the application starts |
| 2.12 | With the provider unset, the application **refuses to start** | the message names `SKILLBRIDGE_AI_PROVIDER` |
| 2.13 | With `provider=mock` in a production deployment, the application **refuses to start** | the message names the mock as a sandbox tool |
| 2.14 | **No migration, no function, no grant, no `V42`** | the migrations folder is unchanged |
| 2.15 | Nothing sensitive is logged | the log of a real call carries the requestId, the outcome, the provider, the model, the latency and sizes — and **not** the question, the topic, the context, the answer or any part of a key |

---

## CP‑3 — the frontend

| # | Criterion | How it is checked |
|---|---|---|
| 3.1 | The three modules are in `frontend-app/src/` at the same relative paths | the tree |
| 3.2 | The imports are the production ones and were **not** rewritten | `./httpClient.js`, `./authSession.js`, `./demoMode.js` |
| 3.3 | The browser calls **only** the three AI routes | the browser check asserts exactly one request to `/api/ai/messages` and nothing else |
| 3.4 | **No provider key, and no provider address, anywhere in the browser** | the browser check scans the requests, the globals and the code the browser was given |
| 3.5 | The two surfaces give the **same** answer | the store test and the browser check |
| 3.6 | A fallback is never drawn as a model answer | `kind` is `fallback` → “Scripted answer”, with no model identifier |
| 3.7 | A refusal is never drawn as an answer | `kind` is `refusal` → **“No answer”**, as a failed line |
| 3.8 | A 401 clears the token, tells the application, and **never falls back** | the frontend test: one renewal, one retry, no loop, no fallback |
| 3.9 | The session hooks are handed to the AI client | `createAiApi({ renewAccessToken, onUnauthenticated })` |
| 3.10 | The topics come from `GET /api/ai/topics` | the two hard-coded lists are gone from the two surfaces |
| 3.11 | The prototype note and the badge are still rendered | they stay until a model is really reachable |
| 3.12 | The AI creates **no CORE state** | the store holds no session, request, payment, notification, wallet or conversation record, and the modules make no write call but `POST /api/ai/messages` |
| 3.13 | The demo and the real gates still work | a guest makes **no** call and consumes no quota; the demo build makes no call at all |

---

## CP‑4 — the tests

| # | Criterion | How it is checked |
|---|---|---|
| 4.1 | The backend suite is green **in the project** | `mvn -q test` |
| 4.2 | The frontend suite is green **in the project** | `npm test` |
| 4.3 | The browser check is green | `npm run qa` (or the project's own check-chat.mjs) |
| 4.4 | **The existing assertions still hold** | `round36`, `round39`, `round16`, `round18`, `check-chat.mjs` |
| 4.5 | **No test was weakened, skipped or deleted** | the diff of the test folders shows only additions and strengthenings |
| 4.6 | The privacy tests still assert on the **captured outbound payload**, with the negative control and the structural assertion by field name | the three tests of `AiPrivacyBoundaryHttpTest` and `AiContextBuilderProjectionTest` are present and green |
| 4.7 | The allowlist is still checked with the **detector** (the recorded functions) | `AiForbiddenFunctionsTest` is present and green |
| 4.8 | The provider isolation tests are still present | `AiProviderSelectionTest` and `AiRealProviderFailureTest` are present and green |
| 4.9 | Every scenario of `scenarios/scenarios.json` has a test | T‑1…T‑34 are each named in a test |

---

## CP‑5 — the public copy

| # | Criterion | How it is checked |
|---|---|---|
| 5.1 | The FAQ and the legal page state **what is sent, to whom, and what is retained** | the owner's wording, reviewed by whoever owns the privacy notice |
| 5.2 | No page claims a live model **before** one is called | the landing wording and the FAQ agree |
| 5.3 | The copy lands **in the same release** as the first real answer | the release notes |
| 5.4 | The prototype note and the badge are **removed** in that same release | they stay until a model is really reachable |

---

## CP‑6 — the final gate

| # | Criterion | How it is checked |
|---|---|---|
| 6.1 | Every changed file is on the approved destination list | the diff against `INTEGRATION-DESTINATIONS.md` |
| 6.2 | **No CORE business logic** was modified | the diff of the CORE folders is empty |
| 6.3 | **No auth or session handling** was modified | `httpClient.js`, `authSession.js`, `apiConfig.js`, `demoMode.js`, `BearerTokens` are untouched |
| 6.4 | **No protected function or migration** was modified | the migrations folder and the functions are untouched |
| 6.5 | **No `V42`** exists | the migrations folder |
| 6.6 | **No credential** is in a repository, a configuration file or a log | the secret scan of the diff, and the deployment's environment |
| 6.7 | **No admin or dispute logic** was modified | the diff |
| 6.8 | **No shared infrastructure** was modified without the owner's approval | the diff, against the list of the fourteen vendored files |
| 6.9 | The AI scope did not widen | the allowlist is exactly the one that was approved |
| 6.10 | Every decision taken during the landing is named, with who took it | the decision notes |
| 6.11 | Every finding that is **still** open is listed with the owner's decision on it | `KNOWN-LIMITATIONS.md` |
| 6.12 | The three promises hold | no CORE state · no profile and no other member's data and no ledger row ever reaches a provider · a provider failure is an honest failure |
| 6.13 | The owner has merged and released | — |
