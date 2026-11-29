# The scenario matrix

Every scenario, the outcome it expects, and the test that proves it. The
authoritative list is `scenarios/scenarios.json`; this table is the readable view of it.

| # | Layer | Scenario | Expected | Proved by |
|---|---|---|---|---|
| T‑1 | backend | a valid token and a valid question | 200, `fallbackUsed:false`, a `requestId`, no e-mail or UUID of the caller in the body | `AiMessagesHttpTest` |
| T‑2 | backend | no token | 401 `AI002`, the provider **not** called | `AiMessagesHttpTest` |
| T‑3 | backend | a token for a suspended member | 403 `AI003`, the provider **not** called | `AiMessagesHttpTest` |
| T‑4 | backend | **the privacy boundary** | the captured outbound payload carries the caller's own skills and **no** e-mail, first name, bio, country, gender, date of birth, request text, ledger row, dispute value or other member's id | `AiPrivacyBoundaryHttpTest` |
| T‑5 | backend | a blank question | 400 `AI001` | `AiMessagesHttpTest` |
| T‑6 | backend | an oversized question | 400 `AI001` | `AiMessagesHttpTest` |
| T‑7 | backend | a provider timeout | 502 `AI005` — and **not** an answer from the mock | `AiProviderTimeoutHttpTest` |
| T‑8 | backend | the quota exhausted | 429 `AI004` | `AiQuotaHttpTest` |
| T‑9 | backend | the assistant disabled in the deployment | 503 `AI006` | `AiDisabledHttpTest` |
| T‑10 | backend | a forged context selector | the injected value is ignored, the payload carries no foreign id | `AiPrivacyBoundaryHttpTest` |
| T‑11 | backend | a provider refusal or an unsafe answer | the moderation hook is consulted, then 502 `AI005` | `AiProviderRefusalHttpTest` |
| T‑12 | frontend | real mode, a signed-in member | one call to `/api/ai/messages`, the server's answer rendered | `ai-api.test.mjs` |
| T‑13 | frontend | real mode, no token | **no** call, the local fallback, no quota consumed | `ai-api.test.mjs` |
| T‑14 | frontend | demo mode | **no** call at all — the request layer is asserted not to be called | `ai-api.test.mjs` |
| T‑15 | frontend | a 401 from the server | the token is cleared, the caller is told it is unauthenticated, **no** silent fallback | `ai-api.test.mjs` |
| T‑16 | frontend | a 429 | the quota notice and the local fallback | `ai-api.test.mjs` |
| T‑17 | frontend | a 502 or a 503 | the local fallback, labelled | `ai-api.test.mjs` |
| T‑18 | frontend | the two surfaces agree | the page and the floating panel give the same answer — one matcher | `ai-store.test.mjs` |
| T‑19 | frontend | the prototype labels | the note and the badge are still rendered; a fallback never looks like a model answer | `ai-store.test.mjs` |
| T‑20 | frontend | the AI creates no CORE state | no session, no request, no payment, no notification; no write calls | `ai-store.test.mjs` |
| T‑21 | browser | `/ai-chat` in real mode | the answer came from the server | `check-ai.mjs` |
| T‑22 | browser | the floating assistant | the same answer as the page | `check-ai.mjs` |
| T‑23 | browser | the network tab | **exactly one** request to `/api/ai/messages`, with the bearer header and **no** provider key anywhere in the browser | `check-ai.mjs` |
| T‑24 | backend | the forbidden functions | every tier‑3 function refuses — a hard failure, not a silent success | `AiForbiddenFunctionsTest` |
| T‑25 | backend | nothing sensitive is logged | the question, the topic, the context, the answer and the key are all absent from the logs | `AiLoggingHttpTest` |
| T‑26 | backend | a misconfiguration | with `provider=real` and no key the application **refuses to start** | `AiMisconfigurationTest` |
| T‑27 | backend | the response size limit | an oversized provider response is refused, not read into memory | `AiOversizedResponseHttpTest` |
| T‑28 | backend | the stateless release | a request carrying `sessionId` is answered, and neither the request nor the response carries one | `AiMessagesHttpTest` |
| T‑29 | backend | the provider is chosen, never defaulted | a missing, an unknown and a sandbox-only provider setting each **refuse the start-up** with a message that names the setting | `AiProviderSelectionTest` |
| T‑30 | backend | a failure of the real provider | 502 `AI005` — and **not** an answer from the mock, which is not even registered | `AiRealProviderFailureTest` |
| T‑31 | backend | the projection is the privacy boundary | every field of every served row is on the allowlist **by name**; the forbidden values are absent, and the negative control proves the fixture really carries them | `AiPrivacyBoundaryHttpTest`, `AiContextBuilderProjectionTest` |
| T‑32 | backend | the allowlist, checked with a detector | a full request calls exactly the four functions of the allowlist, and a forbidden call is recorded as well as refused | `AiForbiddenFunctionsTest` |
| T‑33 | backend | the key and the address of the provider | neither of them is in the body and neither is in a log line | `AiRealProviderFailureTest`, `AiLoggingHttpTest` |
| T‑34 | frontend | the three kinds of a line | a model answer, a scripted fallback and a refusal are three different lines, and a refusal is drawn as **“No answer”** | `ai-store.test.mjs` |

## The suites that run them

| Suite | Command | Count |
|---|---|---|
| backend | `cd backend-impl && mvn -q test` | 59 tests, 16 classes |
| frontend | `cd frontend-impl && npm test` | 30 tests, 3 files |
| browser | `cd frontend-impl && npm run qa` | 11 assertions in one browser run |

## Running the browser check against a real backend

```powershell
$env:SB_QA_API_BASE = "http://localhost:8081/api"
npm run qa
```

The check proxies `/api` to that backend, so the browser's request is a real one with
its real bearer header and it reaches the real server — while the browser still sees
one same-origin request, exactly as the product does.
