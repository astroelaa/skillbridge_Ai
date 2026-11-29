# The contract mapping — every file, and where it goes

**How to read this.** For every file the sandbox contains, this document says: where it
comes from, where it goes in the real project, which real contract it depends on, which
sandbox dependency is only a double, whether the file is copied **directly** or needs an
**adaptation**, and — for the files that are already in the real project — the SHA‑256
that proves the copy is byte-for-byte identical.

> **The wording on compilation.** The backend files are **compile-checked against the
> vendored contracts**: they are compiled against the real project's own contract
> classes, byte-for-byte, in the same package, so the sandbox build exercises exactly the
> types, signatures and error machinery the production build will use. That is a strong
> check — it is **not** a proof of production compatibility. Production compatibility
> additionally depends on the real database, the real tokens, the real provider, the real
> deployment and the two existing surface files, none of which exist in the sandbox. See
> `integration/INTEGRATION-CHECKLIST.md`.

> **The wording on the provider.** The provider is **chosen, never defaulted**
> (`AiProviderGuard`). A deployment that starts without `SKILLBRIDGE_AI_PROVIDER`, or
> with a name that is neither `real` nor `mock`, **refuses to start**; and `mock` is
> refused outside a sandbox, a test or a demo. There is no fallback between providers.

---

## 1. The backend AI code — the deliverable (20 classes)

**Destination for all of these:** `backend/src/main/java/com/skillbridge/backend/api/ai/`
(the package is new; nothing in the real project is modified to receive it).

**Source path** is the path inside `sandbox-ai/backend-impl/src/main/java/com/skillbridge/backend/`.
**Destination** is the path inside the real project.

| # | File | Source path | Destination | Real SkillBridge contract it depends on | Sandbox-only dependency | Transfer |
|---|---|---|---|---|---|---|
| 1 | `AiController.java` | `api/ai/AiController.java` | `backend/src/main/java/com/skillbridge/backend/api/ai/AiController.java` | `@RestApi` and the `/api` prefix (`ApiWebConfig`) · `ApiException` → `ApiExceptionHandler` → `ApiErrorResponse` envelope · `BearerTokens.require`, whose refusal is **mapped** to `AI002` | none in `main` | **direct** |
| 2 | `AiService.java` | `api/ai/AiService.java` | `…/api/ai/AiService.java` | `DatabaseFunctionGateway` (the concrete class) · `ApiFunction` · `AiProvider` · `AiQuotaService` · `AiModerationHook` · `BearerTokens` | the provider bean is chosen by the guard, not by the profile | **direct** |
| 3 | `AiContextBuilder.java` | `api/ai/AiContextBuilder.java` | `…/api/ai/AiContextBuilder.java` | `DatabaseFunctionGateway.callOne/callMany` + the `ApiFunction` enum + the field projection of the allowlist | the data double (a subclass of the same concrete class) | **direct** — the type it injects is the production type |
| 4 | `AiProvider.java` | `api/ai/AiProvider.java` | `…/api/ai/AiProvider.java` | none (its own seam: `ContextBlock`, `ProviderAnswer`) | — | **direct** |
| 5 | `AiProviderPayload.java` | `api/ai/AiProviderPayload.java` | `…/api/ai/AiProviderPayload.java` | the project's `ObjectMapper` (Jackson 3) | — | **direct** |
| 6 | `AiProviderResponses.java` | `api/ai/AiProviderResponses.java` | `…/api/ai/AiProviderResponses.java` | none — the reading of a provider body and the size limit | — | **direct** |
| 7 | `AiProviderFailure.java` | `api/ai/AiProviderFailure.java` | `…/api/ai/AiProviderFailure.java` | none — the one thing a provider may throw | — | **direct** |
| 8 | `AiProviderGuard.java` | `api/ai/AiProviderGuard.java` | `…/api/ai/AiProviderGuard.java` | the project's `skillbridge.<area>.<key>` → `SKILLBRIDGE_*` pattern | — | **direct** — the guard that stops a deployment from answering with the mock |
| 9 | `AiProviderProperties.java` | `api/ai/AiProviderProperties.java` | `…/api/ai/AiProviderProperties.java` | the same pattern | — | **direct** |
| 10 | `OpenAiCompatibleAiProvider.java` | `api/ai/OpenAiCompatibleAiProvider.java` | `…/api/ai/OpenAiCompatibleAiProvider.java` | Spring `RestClient`, already on the classpath through `spring-boot-starter-web` → **no change to the real `pom.xml`** | — | **direct** if the owner picks a compatible provider; otherwise **one new class replaces it** and nothing else changes |
| 11 | `AiQuotaService.java` | `api/ai/AiQuotaService.java` | `…/api/ai/AiQuotaService.java` | none (an in-memory counter) | — | **direct** — the storage is the sandbox/demo default (OD‑D‑1) and is one class |
| 12 | `AiModerationHook.java` | `api/ai/AiModerationHook.java` | `…/api/ai/AiModerationHook.java` | none | — | **direct** (the interface) |
| 13 | `NoOpModerationHook.java` | `api/ai/NoOpModerationHook.java` | `…/api/ai/NoOpModerationHook.java` | none | the no-op implementation | **direct, and it must be replaced.** It accepts everything and **provides NO moderation at all**. A deployment that keeps it has an unmoderated assistant, and nothing in this project may be described as moderated. |
| 14 | `AiErrors.java` | `api/ai/AiErrors.java` | `…/api/ai/AiErrors.java` | `ApiException(code, status, message)` — **`SqlStateMapper` is not involved and is not modified** | — | **direct** |
| 15 | `AiSystemPrompt.java` | `api/ai/AiSystemPrompt.java` | `…/api/ai/AiSystemPrompt.java` | none (one constant next to the code, covered by a test) | — | **direct** |
| 16 | `AiTopicSource.java` | `api/ai/AiTopicSource.java` | `…/api/ai/AiTopicSource.java` | the skills catalogue (the production implementation reads `SkillCatalogReader.catalog()`) | the catalogue fixture | **adapt — one new production class** at integration: an implementation of this interface that reads the catalogue. The interface itself is copied as it is. |
| 17 | `dto/AiMessageRequest.java` | `api/ai/dto/AiMessageRequest.java` | `…/api/ai/dto/AiMessageRequest.java` | the shape of `contracts/ai-messages.contract.json` | — | **direct** |
| 18 | `dto/AiMessageResponse.java` | `api/ai/dto/AiMessageResponse.java` | `…/api/ai/dto/AiMessageResponse.java` | the shape of `contracts/ai-messages.contract.json` | — | **direct** |
| 19 | `dto/AiStatusResponse.java` | `api/ai/dto/AiStatusResponse.java` | `…/api/ai/dto/AiStatusResponse.java` | the shape of `contracts/ai-status.contract.json` | — | **direct** |
| 20 | `dto/AiTopicsResponse.java` | `api/ai/dto/AiTopicsResponse.java` | `…/api/ai/dto/AiTopicsResponse.java` | the shape of `contracts/ai-topics.contract.json` | — | **direct** |

## 1.1 The one class of the AI package that is **NOT** copied

| File | Source path | What it is | What happens to it |
|---|---|---|---|
| `MockAiProvider.java` | `api/ai/MockAiProvider.java` | the deterministic local double of a provider: it answers offline, with no key and no bill, and it keeps every payload it was asked to send | **not copied.** It is a sandbox and test tool. It is registered only when `SKILLBRIDGE_AI_PROVIDER=mock`, and the guard refuses that outside a sandbox, a test or a demo (`SKILLBRIDGE_AI_MOCK_ALLOW=true` to allow it deliberately). It is the reason the privacy boundary can be asserted on the payload that actually left the server. |

## 2. The sandbox backend wiring — **not** part of the deliverable

| File | What it is | What happens to it |
|---|---|---|
| `SandboxBackendApplication.java` | the sandbox's Spring Boot entry point: no DataSource, the real gateway excluded from the scan | **not copied.** In production the real `SkillBridgeBackendApplication` is used and the AI package is scanned normally. |
| `SandboxDatabaseFunctionGateway.java` | the data double: a subclass of the real `DatabaseFunctionGateway` that answers from the fixtures and raises the real SQLSTATEs (`SB062`, `SB079`). It also **records every function it was asked for** — the detector of the allowlist | **not copied.** In production the real gateway answers from the real functions. |
| `SandboxFixtures.java` | the synthetic data of the sandbox, read from `fixtures/` | **not copied.** |
| `SandboxTopicSource.java` | the catalogue fixture as topics | **not copied.** Replaced by the one production class above. |
| `application.yml` (sandbox) | the sandbox's ports, CORS, fixtures path and the `skillbridge.ai.*` defaults | **not copied.** The `skillbridge.ai.*` block is **adapted** into the real `application.yml`; the ports and the fixtures path are sandbox-only. |
| `application-sandbox.yml` | the sandbox profile: it turns the assistant **on**, chooses the **mock** provider explicitly and lists the origins of the harness | **not copied.** |
| `run-mock.ps1`, `run-real.ps1`, `run-real.sh` | the launchers that read `../.env` into the process environment and force the provider and the enabled flag | **not copied.** The real deployment sets the `SKILLBRIDGE_AI_*` variables in its own environment. |
| `pom.xml` | the sandbox build: **no PostgreSQL driver, no Flyway**, `RestClient` from `spring-boot-starter-web` | **not copied.** The real `pom.xml` is not changed at all. |
| `VENDORED.md` | the note about the copied contract classes | **not copied.** |

## 3. The frontend AI modules — the deliverable (3 modules)

**Destination for all of these:** `frontend-app/src/` at the same relative path.

| File | Source path | Real SkillBridge contract it depends on | Sandbox-only dependency | Transfer |
|---|---|---|---|---|
| `src/services/aiFallback.js` | `frontend-impl/src/services/aiFallback.js` | none — pure functions | — | **direct** |
| `src/services/aiApi.js` | `frontend-impl/src/services/aiApi.js` | `./httpClient.js` (`createHttpClient`, `ApiError`) — the only URL builder and the only error shaper · `./authSession.js` (`readAccessToken`, `clearAccessToken`) · `./demoMode.js` | the harness points the base url at the local backend | **direct** — the vendored modules are in the same folder, so the **import paths are already the production ones** |
| `src/store/ai.js` | `frontend-impl/src/store/ai.js` | zustand, the pattern the project's store uses | — | **direct** — a separate file, per the owner's decision. It holds the conversation and the **kind** of every line (`model`, `fallback`, `refusal`). |
| the use of `ChatMessage` | `harness/ChatMessageStub.jsx` | the real component's props: `mine, text, at, tone, state, avatar, hasAvatar, maxWidthClass, bubbleClassName, className, children, actions` | the stub, which accepts exactly those props | **adapt — one import line** (the stub becomes the real component) |

## 4. The frontend harness — **not** part of the deliverable

| File | What it is | What happens to it |
|---|---|---|
| `harness/App.jsx`, `harness/main.jsx`, `harness/styles.css`, `harness/ChatMessageStub.jsx` | a minimal host that mounts the three modules and gives one button per state | **not copied.** The real surfaces (`AiChatPage.jsx`, `FloatingAiAssistant.jsx`) are wired by hand — see `integration/ai-surfaces.excerpt.md`. |
| `index.html`, `vite.config.js` | the harness's build files. The dev server is on **5178** and the port is fixed (`strictPort`), and that port is the one the backend allows and the one the README names | **not copied.** |
| `scripts/tests/ai*.test.mjs` | the frontend scenarios T‑12…T‑20 and T‑34 | **adapt** — moved to `frontend-app/scripts/tests/ai*.test.mjs`, with the imports pointed at the real `services/` and `store/`. |
| `scripts/qa/check-ai.mjs` | the browser scenarios T‑21…T‑23, self-contained over the DevTools Protocol | **adapt** — folded into the project's existing `scripts/qa/check-chat.mjs`, which already owns that job. |
| `src/services/VENDORED.md` | the note about the four copied modules | **not copied.** |

## 5. The vendored contract surface — **not** part of the deliverable

These are **verbatim copies of real project files**. They are already in the real project.
**Do not copy them again** — just import them.

**The hash** is the first 16 hex digits of the SHA‑256 of the sandbox copy. The original
and the copy were compared file by file: **14 of 14 are IDENTICAL**. To re-check:

```powershell
Get-FileHash "<original path>" -Algorithm SHA256
Get-FileHash "<sandbox path>"  -Algorithm SHA256
```

| # | Sandbox copy | The real file | SHA‑256 (first 16) | Status |
|---|---|---|---|---|
| 1 | `backend-impl/.../api/ApiException.java` | `backend/src/main/java/com/skillbridge/backend/api/ApiException.java` | `A65E850634EB4BB2` | **IDENTICAL** |
| 2 | `backend-impl/.../api/ApiExceptionHandler.java` | `backend/src/main/java/com/skillbridge/backend/api/ApiExceptionHandler.java` | `80E6AD3606A45D7A` | **IDENTICAL** |
| 3 | `backend-impl/.../api/ApiErrorResponse.java` | `backend/src/main/java/com/skillbridge/backend/api/ApiErrorResponse.java` | `0D06A304E867B6A2` | **IDENTICAL** |
| 4 | `backend-impl/.../api/ApiFunction.java` | `backend/src/main/java/com/skillbridge/backend/api/ApiFunction.java` | `D550CC95AB6F5228` | **IDENTICAL** |
| 5 | `backend-impl/.../api/SqlParamType.java` | `backend/src/main/java/com/skillbridge/backend/api/SqlParamType.java` | `DFC58F2FAC4380F6` | **IDENTICAL** |
| 6 | `backend-impl/.../api/SqlStateMapper.java` | `backend/src/main/java/com/skillbridge/backend/api/SqlStateMapper.java` | `767882AFE31E67FC` | **IDENTICAL** |
| 7 | `backend-impl/.../api/DatabaseFunctionGateway.java` | `backend/src/main/java/com/skillbridge/backend/api/DatabaseFunctionGateway.java` | `1FDFD7B467DC9B77` | **IDENTICAL** |
| 8 | `backend-impl/.../api/RestApi.java` | `backend/src/main/java/com/skillbridge/backend/api/RestApi.java` | `3268DD6D8E11B4A9` | **IDENTICAL** |
| 9 | `backend-impl/.../api/ApiWebConfig.java` | `backend/src/main/java/com/skillbridge/backend/api/ApiWebConfig.java` | `1CC0E44A4E7A56DB` | **IDENTICAL** |
| 10 | `backend-impl/.../api/auth/BearerTokens.java` | `backend/src/main/java/com/skillbridge/backend/api/auth/BearerTokens.java` | `6F80F5D24DD7B1F1` | **IDENTICAL** |
| 11 | `frontend-impl/src/services/httpClient.js` | `frontend-app/src/services/httpClient.js` | `9EF83766525788BC` | **IDENTICAL** |
| 12 | `frontend-impl/src/services/apiConfig.js` | `frontend-app/src/services/apiConfig.js` | `3AD4B1FA2F20E479` | **IDENTICAL** |
| 13 | `frontend-impl/src/services/authSession.js` | `frontend-app/src/services/authSession.js` | `FE7B1E4C90344A45` | **IDENTICAL** |
| 14 | `frontend-impl/src/services/demoMode.js` | `frontend-app/src/services/demoMode.js` | `36D84D53F245211A` | **IDENTICAL** |

**14 vendored files: 10 Java classes + 4 JS modules. None of them is edited, ever.**

## 6. The documents — **not** part of the deliverable

| File | What happens to it |
|---|---|
| `contracts/*.json` | the reference. The real `docs/` may keep a copy of the contracts; the sandbox's copy is the working one. |
| `scenarios/scenarios.json`, `scenarios/matrix.md` | the scenarios are split: the backend ones into `backend/src/test/java/…/ai/**`, the frontend ones into `frontend-app/scripts/tests/ai*.test.mjs`. |
| `fixtures/*` | **not copied.** They are the sandbox's stand-in for the database. |
| `README.md`, `HANDOFF.md`, `OWNER-DECISIONS.md` | **not copied.** `OWNER-DECISIONS.md` may be kept in `docs/` as the owner's record. |
| `integration/*.md` | **not copied.** They are the owner's landing instructions. |
| `.env.example`, `.gitignore` | **not copied.** The real deployment's environment variables are set by the deployment. |

## 7. The summary — the counts, corrected

| | Count |
|---|---|
| Classes in the AI package (`api/ai/**`, including `dto/`) | **21** |
| Files that are **the deliverable** and are copied **directly** | the **20** backend AI classes + the **3** frontend modules |
| Files of the AI package that are **sandbox-only** and are never copied | **1** — `MockAiProvider.java` |
| Files copied **with an adaptation** | the frontend `ChatMessage` import line · the `AiTopicSource` production implementation · the `skillbridge.ai.*` configuration block · the two test suites |
| Files that are **sandbox-only** and are never copied | the sandbox application, the data double, the fixtures holder, the sandbox topic source, the harness, the launchers, the sandbox `pom.xml`, the fixtures |
| Files that are **already in the real project** and must not be copied again | the **14** vendored contract files (10 Java + 4 JS) — 14 of 14 hash-identical |
| New database objects | **none.** No migration, no function, no grant. `V42` stays reserved. |
| Changes to the real `pom.xml` | **none.** `RestClient` is already on the classpath. |
| Changes to `SqlStateMapper` | **none.** |

> The previous version of this document said "the 11 backend AI classes" and listed 11 of
> them. The package holds **21** classes, **20** of which are the deliverable. The nine
> that were missing from the table are now in it: `AiProviderPayload`,
> `AiProviderResponses`, `AiProviderFailure`, `AiProviderGuard`, `NoOpModerationHook` and
> the four DTOs.
