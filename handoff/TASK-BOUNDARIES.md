# Your boundaries — what you do, what you own, what is forbidden

## 1. What you are doing

You are landing the **SkillBridge AI assistant** into SkillBridge: a read-only assistant
that answers a signed-in member's questions **from that member's own account data**,
through the server, with a provider on the other side.

In the sandbox you develop and prove it. In the project you land it, wire it to the two
existing surfaces, and hand it back for review.

**You are not building a product feature beyond the AI module.** You are landing the
module that was built and proven in the sandbox.

## 2. What you own

| | |
|---|---|
| The AI backend | `backend/src/main/java/com/skillbridge/backend/api/ai/**` (the 20 classes that are copied) |
| The AI frontend | `frontend-app/src/services/aiFallback.js`, `services/aiApi.js`, `store/ai.js` |
| The tests that prove them | the backend suite, the frontend suite, the browser assertions |
| The wiring of the two surfaces | `AiChatPage.jsx` and `FloatingAiAssistant.jsx` — the AI-relevant regions only |
| The names, the structure, the wording of the messages | they are yours |

You may **strengthen** a test. You may **never** weaken, skip or delete a test to make
something pass, and you may never change a contract to match an implementation.

## 3. What is forbidden — without exception

| # | Forbidden | Why |
|---|---|---|
| 1 | **Modifying the CORE business logic** | The AI is a dependent of CORE, never the other way round. |
| 2 | **Modifying auth or session handling** | The AI uses the project's own `httpClient.js` / `authSession.js` and `BearerTokens`. You add **no** second authentication path. |
| 3 | **Modifying protected database functions or migrations** | The AI reads through the existing `sb_get_my_skills` / `sb_list_my_requests` / `sb_list_my_sessions` / `sb_get_my_wallet` and nothing else. |
| 4 | **Touching the database or creating `V42`** | The AI needs **no** migration, **no** function and **no** grant. `V42` stays reserved. |
| 5 | **Accessing production credentials or real member data** | The sandbox holds synthetic data only. |
| 6 | **Changing the admin or dispute logic** | The AI inherits no administrative capability. |
| 7 | **Expanding the AI scope** | The allowlist, the routes, the codes and the read-only rule are fixed (`OWNER-DECISIONS.md`). |
| 8 | **Modifying shared project infrastructure without explicit owner approval** | `ApiException`, `ApiExceptionHandler`, `ApiFunction`, `SqlStateMapper`, `DatabaseFunctionGateway`, `RestApi`, `ApiWebConfig`, `BearerTokens`, `httpClient.js`, `authSession.js`, `demoMode.js`, `apiConfig.js` — **read them, import them, never edit them**. |
| 9 | **Merging or deploying** | The owner reviews and merges. You push a branch and open a request. |
| 10 | **Describing the assistant as moderated** | The `NoOpModerationHook` provides **no** moderation at all. |
| 11 | **Widening the context allowlist** | Not even by one field. See `OWNER-DECISION-LIST.md` → B‑2. |
| 12 | **Adding a fallback from a real provider to the mock** | A silent downgrade hides a broken deployment behind a working screen. |

## 4. The stopping rule

> If a change seems to need anything in §3, **stop and write it down for the owner.**
> Do not resolve it in the code.

Concretely, stop and ask when:

* a test fails for a reason that is not in `KNOWN-LIMITATIONS.md`;
* the real database's function returns a **different field name** than the sandbox's
  double (check 1 of `ACCEPTANCE-CRITERIA.md` — this is the most likely surprise);
* the provider you are told to use does not speak the OpenAI-compatible shape;
* the quota needs a durable counter (that is `V42`, and it is reserved);
* a moderation policy is needed (that is a decision, and there is a seam for it);
* any change would touch a file that §3 lists.

## 5. How the work is reviewed

| What you produce | What happens |
|---|---|
| A branch per checkpoint (see `INTEGRATION-ROADMAP.md`) | The owner reviews each one against `ACCEPTANCE-CRITERIA.md` before the next begins |
| The decision notes you could not resolve | They go to the owner with the branch — **never** into the code |
| The final integration | The **final owner approval gate** (`REVIEW-PLAN.md`) — nothing lands without it |

## 6. The honest statement you will need

When the work is done, the product must be able to say, in writing, what the assistant
sends, to whom, and what it retains. That statement is written by the **owner**
(`OWNER-DECISIONS.md` → C‑1), and it lands **in the same release as the first real
answer** — never before.
