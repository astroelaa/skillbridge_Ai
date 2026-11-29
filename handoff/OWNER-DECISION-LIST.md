# The owner decision list — what Alaa may **not** decide

Every decision below is **the owner's**. The sandbox holds a named, tested default for
each one, so Alaa never has to guess — and he may not change a default without the
owner. The full table is `OWNER-DECISIONS.md`; this is the working list for the
integration, with the new items Phase 1.1 added.

## The rule

> If a decision appears here, **write it down and hand it back**. Do not resolve it in
> the code. (`OWNER-DECISIONS.md` §F)

---

## A. Blocking the landing — the owner must answer **before** the code is finished

| # | The decision | The options | The sandbox's default (in place, tested, pinned) | What it decides |
|---|---|---|---|---|
| **B‑1** | **Which provider** | any hosted model · a self-hosted model | the generic OpenAI-compatible adapter, **for testing only** — not a commitment | the latency, the cost, the data-processing terms, and **whether a member's context may be used for training** — a privacy commitment the product must be able to make in writing. It also decides whether the adapter is the production adapter or is replaced by one new class |
| **B‑2** | **The exact context allowlist** | the §4.5 allowlist · narrower · wider | the allowlist of `contracts/db-context-allowlist.json`, with **no profile at all** | the exact fields the context builder may assemble. A wider list puts a member's data in a third party's hands; a narrower one makes the assistant less useful |
| **B‑3** | **Cost control and guest access in production** | per-member hourly quota · global quota · no quota · guests may consume quota | a server-side per-hour quota; guests get the local fallback only and consume no quota | the 401/403/429 branches, and whether the route stays a guest route. No quota means an unbounded bill and an open proxy |

## B. Blocking only the public copy — the code may land first

| # | The decision | The default |
|---|---|---|
| **C‑1** | **Which public copy is authoritative** — the FAQ/legal wording ("no model is called") or the landing wording ("AI-powered", "available 24/7"). Both cannot be published | the **honest** wording. The landing page's claims are not changed in this phase. The legal page needs whoever owns the privacy notice, and it must state **what is sent, to whom, and what is retained** |

## C. New in Phase 1.1 — the owner decides before the integration

| # | The decision | Why it needs the owner | The default in place |
|---|---|---|---|
| **N‑2** | **The moderation policy** | a policy that filters or refuses content is a product decision, with a legal dimension | the no-op hook: **no moderation at all**. The integration may ship it **only** with that written down |
| **N‑3** | **The durable quota (D‑1)** — in memory, per instance, lost on a restart, keyed on the token hash (a token refresh = a fresh bucket) | a durable counter needs a **migration**, and `V42` is reserved | the in-memory counter, documented as a sandbox/demo implementation, **not** a production commitment |
| **N‑4** | **The provider host allowlist** | the base url is operator-configured, so the risk is low — but whether a deployment may point the AI at an arbitrary host is a deployment decision | none today: whatever `SKILLBRIDGE_AI_BASE_URL` says |

## D. The decisions that are already answered — implement them exactly

| # | The answer |
|---|---|
| A‑1 | **The backend proxies the call.** The browser may never contact the provider. The key never leaves the server |
| A‑2 | **Guests use the local fallback only.** No quota, no model |
| A‑3 | **Every authenticated caller is subject to a server-side quota** |
| A‑4 | **The AI is read-only.** It proposes; the member acts |
| A‑5 | **Stateless v1.** No conversation is stored; no `sessionId` anywhere |
| A‑6 | **The final provider is deferred.** The adapter is for testing only |
| A‑7 | **`SqlStateMapper` is not modified** |
| A‑8 | **A blank or invalid question is `AI001` / 400** |
| A‑9 | **The conversation store is a separate `store/ai.js`** |
| A‑10 | **The fallback corpus is a placeholder corpus only** |
| A‑11 | **Streaming is out of scope** |
| A‑12 | **The public and legal copy is unchanged in this phase** |
| N‑1 | **The contract lists `skillId`.** The catalogue id is allowed to travel: it is `public.skills.id` — public catalogue data, the same value for every member who has that skill — and it is **not** a member id, a request id or a session id. The **contract** moved (`contracts/db-context-allowlist.json`, the skills section); the code projection, the privacy safeguards and the tests are **unchanged**. See `KNOWN-LIMITATIONS.md` §1.9 |

## E. The decisions that are Alaa's

The code, the structure, the names, the projection of the allowed fields, the tests, the
seam designs, and the wording of the messages.

## F. How a decision reaches the owner

Write it down as a **note**, with: the decision, the options, what each option costs,
and the sandbox default that stands until the owner answers. Put the note with the
branch — **never** resolve it in the code. The decision then travels through
`REVIEW-PLAN.md`, checkpoint by checkpoint.
