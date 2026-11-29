# The owner decisions

**These are not yours to decide.** This file exists so that you never have to guess, and
never have to choose. Every decision below is either already answered by the owner, or
implemented in the sandbox as a **named, tested default** that you must not change
without the owner.

If you think a decision in this file is wrong, write it down and hand it back. Do not
resolve it in the code.

---

## A. Already answered by the owner — implement exactly this

| # | Decision | The answer |
|---|---|---|
| A‑1 | **Provider connection architecture** | **The backend proxies the call.** The browser may never contact the provider. The key never leaves the server. |
| A‑2 | **Guest access** | **Guests use the local fallback only.** A guest consumes no quota and reaches no model. |
| A‑3 | **Authenticated callers and the quota** | **Every authenticated caller is subject to a server-side quota.** |
| A‑4 | **May the AI create CORE state?** | **No. The AI is read-only.** It proposes; the member acts. |
| A‑5 | **Conversation persistence** | **Stateless v1.** No conversation is stored, no `sessionId` exists in the request or the response. |
| A‑6 | **The final provider** | **Deferred.** The provider is not decided. The OpenAI-compatible adapter exists **for testing only** and is not a commitment about which provider will be used. |
| A‑7 | **`SqlStateMapper`** | **Not modified.** The `AI*` codes are application codes and travel through `ApiException`. |
| A‑8 | **A blank or invalid question** | **`AI001` / 400.** |
| A‑9 | **The conversation store** | **A separate `store/ai.js`**, not a slice of `auth.js`. |
| A‑10 | **The fallback corpus** | **A placeholder corpus only.** The real product copy is not in the pack. |
| A‑11 | **Streaming** | **Out of scope.** The shared HTTP client cannot stream, and a shared module the AI may only read is not to be changed. |
| A‑12 | **The public and legal copy** | **Unchanged in this phase.** No page may claim a live model while none is called. |

---

## B. Blocking the implementation — the owner must answer before the AI code is finished

| # | Decision | Options | Why it blocks | The sandbox default until it is answered |
|---|---|---|---|---|
| **B‑1** | **Which provider** (§8.1) | any hosted model · a self-hosted model | It decides the latency, the cost, the data-processing terms, and **whether a member's context may be used for training** — a privacy commitment the product must be able to make in writing. It also decides whether the OpenAI-compatible adapter is the production adapter or is replaced by one new class. | The generic OpenAI-compatible adapter, used **for testing only**. It is not a commitment, and the product copy stays honest. |
| **B‑2** | **The exact context allowlist** (§8.3 + §4.5) | the §4.5 allowlist · narrower · wider | It decides the exact fields the context builder may assemble, and therefore the shape of the projection code. A wider list puts a member's data in a third party's hands; a narrower one makes the assistant less useful. | The §4.5 allowlist, with **no profile at all** — the owner removed `sb_get_my_profile` from the AI context in v1, so no first name, no e-mail, no bio, no country, no gender, no date of birth reaches the provider. The free text of a request and the ledger rows never travel either. |
| **B‑3** | **Cost control and guest access in production** (§8.6) | a per-member hourly quota · a global quota · no quota · guests allowed to consume quota | It decides the 401 / 403 / 429 branches you implement, and whether the route stays a guest route. No quota means an unbounded bill and an open proxy. | A server-side per-hour quota; guests get the local fallback only and consume no quota. See also **D‑1** for the key it is bucketed by. |

---

## C. Blocking only the public copy — not the code

| # | Decision | The sandbox default |
|---|---|---|
| **C‑1** | **Which public copy is authoritative** (§8.9) — the FAQ/legal wording ("no model is called") or the landing wording ("AI-powered", "available 24/7"). Both cannot be published. | The **honest** wording. The landing page's claims are not changed in this phase. The legal page needs whoever owns the privacy notice, and it must state what is sent, to whom, and what is retained. |

---

## D. Simulated in the sandbox — the owner decides, and the safe default stands until then

Each of these is implemented as a **named default behind a seam**, with the default
**pinned by a test** so that a silent change breaks the suite. You may not change them.

| # | Decision | The default in the sandbox | The seam |
|---|---|---|---|
| **D‑1** | **The quota — ONE decision covering both its storage and its lifetime.** The two questions are the same question: a counter that lives in memory and dies with the process is not a quota a deployment can rely on. | The counter is **in memory**, keyed on the SHA‑256 of the bearer token, with an hourly window. A restart resets every counter. **This is a sandbox and demo implementation. It is NOT a production commitment.** In production the owner must choose a durable counter (a database counter, which would need a migration and is reserved as V42) or accept, in writing, that a restart clears the counters. | `AiQuotaService` — one class, one file; changing the storage does not touch the caller. |
| **D‑2** | **Why the token hash and not the member id** | The member id lives in the caller's profile, and the owner removed the profile from the AI context in v1. Reading it to key a counter would re-open the very door the owner closed. The token hash is a server-side, non-reversible key that needs no profile read. **Known limitation:** a member who refreshes their token gets a fresh bucket. | — |
| **D‑3** | **Conversation retention** (§8.4) | **Stateless.** The server stores nothing. | The contract has no `sessionId` field at all. |
| **D‑4** | **Moderation** (§8.5) | The no-op hook accepts everything. | `AiModerationHook` — an interface with a placeholder implementation. **The no-op hook provides no moderation at all.** It is not a filter, it refuses nothing, and nothing in this sandbox may be described as moderated. |
| **D‑5** | **Prompt ownership and versioning** (§8.7) | One system prompt, in the repository next to the code, covered by a test. | One constant, one test. |
| **D‑6** | **The scope tier** (§8.8) | The AI integration is a Phase 7 item; the CORE remediation does not wait for it. | No code effect. |
| **D‑7** | **The canonical configuration block** (§8.10) | The backend owns the configuration (`skillbridge.ai.*` → `SKILLBRIDGE_AI_*`); the frontend block is reduced to one key, and in this sandbox the frontend has **no** provider configuration at all. | `AiProviderProperties`. |
| **D‑8** | **The topics source** | The topics are derived from the **skills catalogue**, never hard-coded. In the sandbox they come from the catalogue fixture; in production they come from the catalogue the product already reads. | `AiTopicSource` — an interface. One small production class is added at integration time. |

---

## E. Recommended defaults — confirmed by the owner in this phase

| # | Decision | The answer |
|---|---|---|
| **E‑1** | The shared contract classes are shipped to the sandbox **verbatim** (10 Java classes, 4 JS modules) | **Yes.** It is the minimum compile set, and it is what makes "it compiles in the sandbox" mean "it compiles in production". |
| **E‑2** | The AI-relevant regions of the two existing surface files are given as **excerpts** | **Yes.** It lets the wiring be written against real code rather than a description. |
| **E‑3** | The literal product scripted-answer text | **Not included.** A placeholder corpus only (see A‑10). |
| **E‑4** | The blank/invalid question code | `AI001` / 400 (see A‑8). The specification's own error table and scenario T‑5 agree; one line in the specification disagrees and is a typo. |
| **E‑5** | The `AI*` codes and `SqlStateMapper` | The codes are application codes; `SqlStateMapper` is not modified (see A‑7). |
| **E‑6** | Streaming | Out of scope (see A‑11). |
| **E‑7** | The response-size limit and the connection timeouts | Implemented: a connect timeout, a read timeout, a maximum response size that is **refused rather than read into memory**, and a maximum answer length. |
| **E‑8** | Provider configuration is **server-side only** | The key, the base url, the model and the limits are read from the server's environment. `GET /api/ai/status` exposes `enabled`, `model`, `remainingThisHour` and `fallbackAvailable` — and nothing else. |
| **E‑9** | A misconfiguration never falls back from the real provider to the mock | With `provider=real` and no key, the application **refuses to start**. At runtime a provider failure is an honest `AI005`. There is no automatic downgrade, ever. |

---

## F. The question to ask yourself before you design anything

> *Which of these decisions are mine, and which are the owner's?*

**Yours:** the code, the structure, the names, the projection of the allowed fields, the
tests, the seam designs, the error messages' wording.

**The owner's:** A‑1…A‑12, B‑1…B‑3, C‑1, D‑1…D‑8, E‑1…E‑9.

If you find yourself choosing a provider, widening the allowlist, giving guests model
access, adding a `sessionId`, turning on streaming, or describing the no-op moderation
hook as if it moderated something — **stop**. That is the owner's decision, and the
sandbox already holds the safe default.
