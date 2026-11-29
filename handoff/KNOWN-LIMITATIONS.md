# The known limitations — what is **not** proven here, and what is carried forward

**Nothing in this file was fixed during the handoff preparation.** Each item is
carried forward with its exact location, so that nobody discovers it in production.

Two kinds of items live here:

* **§1 — the findings carried forward from Phase 1.1** (the audit's remaining ones).
* **§2 — the limits of the sandbox itself** (what a sandbox can never prove).

---

## 1. The findings carried forward

### 1.1 A 200 with a malformed or empty answer is still shown as a model answer

| | |
|---|---|
| **Where** | `frontend-impl/src/services/aiApi.js:239` |
| **What** | `serverResult()` accepts any 200 whose `answer` is a string. A server that answers `200 {"answer":""}` — or a body of a shape nobody expected — is rendered as a **“Model answer”** with nothing in it. The body is not validated against the contract |
| **Why it was not fixed** | outside the five blocking conditions of Phase 1.1 |
| **How it would show** | a person sees an empty bubble labelled “Model answer”, and nothing in the log says why |
| **The fix, when it is wanted** | validate the 200 body against `contracts/ai-messages.contract.json` in `serverResult()` and treat a body that does not match as a server failure (`AI007`-like) rather than as an answer |

### 1.2 `fallbackUsed` is read as a strict boolean

| | |
|---|---|
| **Where** | `frontend-impl/src/services/aiApi.js:256` |
| **What** | `body.fallbackUsed === true` — a server that sends the string `"true"` is **not** treated as a fallback, and its answer is shown as a model answer |
| **The fix** | read it as a truthy value, or validate the body (see 1.1) |

### 1.3 The topic is truncated in the client instead of refused by the server

| | |
|---|---|
| **Where** | `frontend-impl/src/services/aiApi.js:357` |
| **What** | `topic.trim().slice(0, 120)` — a topic longer than the contract's limit is cut silently, so the server never answers `AI001` for it. The contract says a longer topic is `AI001` / 400 |
| **The fix** | send the topic as it is and let the server refuse it, so that one rule owns the limit |

### 1.4 The AI status is never read by the store

| | |
|---|---|
| **Where** | `frontend-impl/src/store/ai.js` (no call to `api.status()`) |
| **What** | the quota left in this hour and the "the assistant is switched off" state are **not** surfaced. The member finds out by hitting `AI004` or `AI006` |
| **Why it matters** | `GET /api/ai/status` exists exactly so that the interface can show an honest state instead of discovering an outage by failing |
| **The fix** | read the status when the surface mounts and when a call is refused, and render `remainingThisHour` |

### 1.5 The status under-reports the model

| | |
|---|---|
| **Where** | `backend-impl/src/main/java/com/skillbridge/backend/api/ai/AiService.java:174` |
| **What** | the status reports the **configured** model (`skillbridge.ai.model`), which is empty in the sandbox, while the mock answers under the name `sandbox-mock`. A caller therefore sees `model: null` and an answer that carries `sandbox-mock` |
| **The fix** | let the status report the model the provider actually answers under |

### 1.6 The quota is in memory, per instance, and keyed on the token

| | |
|---|---|
| **Where** | `backend-impl/src/main/java/com/skillbridge/backend/api/ai/AiQuotaService.java:38,64-78` |
| **What** | the counter lives in the memory of one process: a restart clears every counter, several instances each have their own, and a member who **refreshes their token gets a fresh bucket**. The counter is keyed on the SHA‑256 of the bearer token (the reason: the profile is not read — see OD‑D‑2) |
| **Why it is not fixed** | it is the owner's decision (OD‑D‑1 / `OWNER-DECISION-LIST.md` → N‑3). A durable counter needs a **migration**, and `V42` is reserved |
| **What production must do** | choose a durable counter, or accept in writing that a restart clears the counters |

### 1.7 The moderation hook provides no moderation

| | |
|---|---|
| **Where** | `backend-impl/src/main/java/com/skillbridge/backend/api/ai/NoOpModerationHook.java:8-19` |
| **What** | it accepts everything, filters nothing, classifies nothing and refuses nothing. **Nothing in this project is moderated**, and nothing may be described as moderated |
| **What production must do** | replace it with a policy, or record in writing that the assistant is deliberately unmoderated (OD‑D‑4 / `OWNER-DECISION-LIST.md` → N‑2) |

### 1.8 There is no host allowlist for the provider

| | |
|---|---|
| **Where** | `backend-impl/src/main/java/com/skillbridge/backend/api/ai/OpenAiCompatibleAiProvider.java:102-109` |
| **What** | the base url is whatever `SKILLBRIDGE_AI_BASE_URL` says. The value comes from the **deployment's environment** — never from a request — so the exposure is low, but a deployment can point the AI at any host it can reach |
| **The fix, when it is wanted** | an allowlist of hosts in the configuration, checked when the adapter is built |

### 1.9 The `skillId` discrepancy — **resolved by the owner (N‑1)**

| | |
|---|---|
| **Where** | `contracts/db-context-allowlist.json` (the skills section, `allowedFields`) against `backend-impl/src/main/java/com/skillbridge/backend/api/ai/AiContextBuilder.java:51` |
| **What it was** | the contract listed the skills fields as `name, category, level, type`, while the code allowed `skillId` as well — and the contract's **own note** said the catalogue id may travel, so the contract contradicted itself |
| **The decision** | the **contract** moved: `skillId` is now listed in the skills `allowedFields`. The **code projection, the privacy safeguards and the tests are unchanged** |
| **Why it is safe** | `skillId` is `public.skills.id` — the id of a row in the **shared catalogue**, the same value for every member who has that skill. It is **not** a member id, a request id or a session id. The caller's own `level` and `type` come from `user_skills`, and that pivot table has **no id column of its own**, so no member-row identifier can reach the provider through this field |
| **How it was verified** | `sb_get_my_skills` (`V39`, lines 298‑321) builds `'skillId', s.id` from `public.skills`; `V1` (lines 42‑59) shows the catalogue table and the pivot; every other `skillId` in the schema is likewise a reference to `skills` |

### 1.10 Two contract lines were corrected during the handoff preparation

`contracts/provider-adapter.contract.json` stated `"default": "mock"` for
`skillbridge.ai.provider`. That was true before Phase 1.1 and **false after it** — the
provider is now chosen, never defaulted, and a deployment that starts without one
refuses to start. The line was corrected to state the new truth.

`contracts/db-context-allowlist.json` did not list `skillId` in the skills
`allowedFields`, while the code and the contract's own note said it travels. The
owner's decision **N‑1** (§1.9) settled it, and the line was corrected.

**These are the only contract changes in this round, and they are declared here rather
than done silently.**

---

## 2. The limits of the sandbox — what it can never prove

| # | Not proven here | Why it cannot be | How it is verified later |
|---|---|---|---|
| 1 | **The real database's field names** | the sandbox answers from fixtures with the shapes the real functions are expected to have | check 1 of `ACCEPTANCE-CRITERIA.md` |
| 2 | **The real SQLSTATEs** (`SB062` for a suspended account, the token states) | the sandbox's double raises the same codes, but it is a double | check 2 |
| 3 | **The real tokens and their real refusals** | the sandbox has synthetic tokens of its own | check 3 |
| 4 | **The real deployment's CORS origins and the real session refresh** | the sandbox uses the vendored classes with a synthetic session | check 6 and check 7 |
| 5 | **The real provider's API shape, latency, cost and data-processing terms** | the provider is the owner's decision (B‑1) | the owner's own trial with a real key |
| 6 | **The real catalogue** (`SkillCatalogReader.catalog()`) | the sandbox reads a catalogue fixture | check 4 |
| 7 | **The two surface files** | they are not in the package — only their AI-relevant regions are | check 5 |
| 8 | **Production compatibility** | the package is **compile-checked against the vendored contracts** — the real project's own classes, byte for byte, in the same package. That is a strong check and **not** a proof of production compatibility | check 8 |
| 9 | **The behaviour under a real load** | the quota is in memory and there is one instance | the owner's own deployment |

---

## 3. What **is** proven here

| | How |
|---|---|
| The seven codes and their statuses | the backend suite drives every one of them through the real HTTP layer |
| The order of the checks | the suite asserts that the provider is **not** called for `AI001`…`AI004`, `AI006` |
| The privacy boundary | on the **captured outbound payload**, with a negative control and a structural assertion by field name — plus a projection test that runs without HTTP at all |
| The allowlist | with a **detector**: the gateway records every function it was asked for, and the suite asserts that a full request calls exactly the four |
| The provider isolation | the suite asserts that a missing, an unknown and a sandbox-only provider setting each **refuse the start-up**, and that a failure of the real provider is never answered from the mock |
| The key never travels | the suite asserts that neither the key nor the provider's address is in a response body or in a log line — even when the provider echoes them back |
| The auth flow | one renewal, one retry, no loop, no silent fallback — proven in the frontend suite |
| The three kinds of answer | proven in the frontend suite and visible in the browser check |
| The browser reaches only the AI routes | the browser check asserts **exactly one** request, with the bearer header and **no provider key** anywhere in the browser |
| The build | 59 backend tests on **JDK 17.0.12 and JDK 21.0.5**, 30 frontend tests, the Vite build, and the browser check against **both** a stub and a live backend |

## 4. The three promises that must survive the landing

1. **The AI creates no CORE state.**
2. **No profile, no other member's data, no ledger row, no free text ever reaches a provider.**
3. **The provider is reached from the server, and a failure of it is an honest failure — never a silent downgrade.**
