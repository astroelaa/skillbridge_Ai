# The approved destinations — where every file goes

**The full table is `CONTRACT-MAPPING.md`** (every file, its source path, its
destination, its dependency, its transfer status). This is the condensed view you work
from.

## The three destinations

| What | Where in SkillBridge | Note |
|---|---|---|
| the AI backend | `backend/src/main/java/com/skillbridge/backend/api/ai/` | a **new** package — nothing existing is modified to receive it |
| the AI frontend | `frontend-app/src/` at the same relative path (`services/aiFallback.js`, `services/aiApi.js`, `store/ai.js`) | the import paths are **already** the production ones |
| the two surfaces | `frontend-app/src/pages/negotiation/AiChatPage.jsx` and `frontend-app/src/components/layout/FloatingAiAssistant.jsx` | **wired by hand** — the AI-relevant regions are in `integration/ai-surfaces.excerpt.md` |

## The backend — 20 classes copied, 1 that stays behind

| Class | Transfer |
|---|---|
| `AiController` · `AiService` · `AiContextBuilder` · `AiProvider` · `AiProviderPayload` · `AiProviderResponses` · `AiProviderFailure` · `AiProviderGuard` · `AiProviderProperties` · `OpenAiCompatibleAiProvider` · `AiQuotaService` · `AiModerationHook` · `NoOpModerationHook` · `AiErrors` · `AiSystemPrompt` · `AiTopicSource` · `dto/AiMessageRequest` · `dto/AiMessageResponse` · `dto/AiStatusResponse` · `dto/AiTopicsResponse` | **direct** — copied as they are |

| Class | Transfer |
|---|---|
| `MockAiProvider` | **not copied** — a sandbox and test tool; the guard refuses it outside a sandbox/test/demo |

**One new production class is written at integration**: the `AiTopicSource`
implementation that reads `SkillCatalogReader.catalog()`. The interface already exists in
the AI package; the implementation does not, and it is yours to write.

### Two files in the package need a decision, not a copy

| File | What it needs |
|---|---|
| `NoOpModerationHook` | it is copied so that the application starts, and it provides **no moderation**. Replace it with a real policy, or record in writing that the assistant is deliberately unmoderated |
| `backend-impl/pom.xml` | **not copied.** The real `pom.xml` needs **no change at all**: `RestClient` is already on the classpath through `spring-boot-starter-web`. Only the `java.version` property goes back to 21 |

## The frontend — 3 modules, one import line

| File | Transfer |
|---|---|
| `src/services/aiFallback.js` | **direct** |
| `src/services/aiApi.js` | **direct** — it imports `./httpClient.js`, `./authSession.js` and `./demoMode.js`, and those are the production paths |
| `src/store/ai.js` | **direct** — a separate file, per the owner's decision |
| the use of `ChatMessage` | **one import line**: the harness's `ChatMessageStub.jsx` becomes the real `components/ui/ChatMessage.jsx`. The stub accepts exactly the same props |

## The configuration

| From | To | What |
|---|---|---|
| `backend-impl/src/main/resources/application.yml` | the real `backend/src/main/resources/application.yml` | **only the `skillbridge.ai.*` block** is adapted. The ports, the CORS and the fixtures path are sandbox-only |
| `backend-impl/src/main/resources/application-sandbox.yml` | — | **not copied.** It is the sandbox profile |
| `backend-impl/run-*.ps1` · `run-real.sh` | — | **not copied.** The real deployment sets the `SKILLBRIDGE_AI_*` variables in its own environment |
| `.env.example` | — | **not copied.** It is the sandbox's template |

## The tests — where they land

| From | To |
|---|---|
| `backend-impl/src/test/**` | `backend/src/test/java/com/skillbridge/backend/api/ai/**` (and the sandbox-only ones stay sandbox-only) |
| `frontend-impl/scripts/tests/ai*.test.mjs` | `frontend-app/scripts/tests/ai*.test.mjs`, with the imports pointed at the real `services/` and `store/` |
| `frontend-impl/scripts/qa/check-ai.mjs` | folded into the project's existing `frontend-app/scripts/qa/check-chat.mjs`, which already owns that job |

## The fourteen vendored files — import them, never copy them

| Kind | Files |
|---|---|
| Java (10) | `api/ApiException` · `ApiExceptionHandler` · `ApiErrorResponse` · `ApiFunction` · `SqlParamType` · `SqlStateMapper` · `DatabaseFunctionGateway` · `RestApi` · `ApiWebConfig` · `auth/BearerTokens` |
| JavaScript (4) | `src/services/httpClient.js` · `apiConfig.js` · `authSession.js` · `demoMode.js` |

All fourteen are **byte-for-byte identical** to the project's files (SHA‑256 verified).
They are already in the project: **do not copy them again**.

## What lands nowhere

| Path | Why |
|---|---|
| `backend/…/sandbox/**` (4 classes) | the sandbox application, the data double, the fixtures holder, the sandbox topic source |
| `frontend-impl/harness/**` | the disposable harness |
| `fixtures/**` | the sandbox's stand-in for the database |
| `contracts/` · `scenarios/` · `README.md` · `HANDOFF.md` · `OWNER-DECISIONS.md` · `integration/` | the reference, not code — the owner may keep a copy in `docs/` |

## The three things that are never created

| | |
|---|---|
| **New database objects** | **none.** No migration, no function, no grant. `V42` stays reserved. |
| **Changes to the real `pom.xml`** | **none** |
| **Changes to `SqlStateMapper`** | **none** |
