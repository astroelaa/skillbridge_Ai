# The dependency map — what depends on what

## 1. The seams — the four places where the sandbox stops and the project starts

Every seam is an **interface** in the AI package, so the production implementation is a
new class and nothing above it changes.

| Seam | Interface | The sandbox's stand-in | The production implementation |
|---|---|---|---|
| **The provider** | `AiProvider` (`api/ai/AiProvider.java`) | `MockAiProvider` — deterministic, records every outbound payload | `OpenAiCompatibleAiProvider` — or **one new class** if the owner picks another shape |
| **The topics** | `AiTopicSource` (`api/ai/AiTopicSource.java`) | `SandboxTopicSource` — the catalogue fixture | **one new class you write**: reads `SkillCatalogReader.catalog()` |
| **The moderation** | `AiModerationHook` (`api/ai/AiModerationHook.java`) | `NoOpModerationHook` — accepts everything | **a policy, or an explicit decision to ship unmoderated** (see `OWNER-DECISION-LIST.md`) |
| **The quota** | `AiQuotaService` (`api/ai/AiQuotaService.java`) | the same class, in memory | **the same class, or a durable counter** — a durable one needs `V42`, which is reserved |

## 2. The backend — the dependency direction

```
  AiController ──► AiService ──► AiProvider          (the seam: mock | openai-compatible)
                        │
                        ├──► AiContextBuilder ──► DatabaseFunctionGateway (the project's class)
                        │                              └──► ApiFunction (the enum: 59 functions)
                        ├──► AiQuotaService
                        ├──► AiModerationHook (the seam: no-op today)
                        └──► AiProviderProperties (skillbridge.ai.* → SKILLBRIDGE_AI_*)

  AiProviderPayload ──► the builder of the outbound body (ONE builder for both providers)
  AiProviderResponses ──► the reading of a provider body (the size limit, the answer cut)
  AiProviderFailure ──► the one thing a provider may throw (never a key, never a URL)
  AiProviderGuard ──► the choice of the provider (before any bean is built)
  AiErrors ──► ApiException ──► ApiExceptionHandler ──► ApiErrorResponse (the project's envelope)
  BearerTokens ──► the one place an Authorization header is read (the project's class)
```

**The rule of the arrow:** every arrow points at a class that is **either** in the AI
package **or** in the project's shared contract set. The AI package never depends on
anything the project does not already have.

### The shared classes the AI package uses (10 Java)

`ApiException` · `ApiExceptionHandler` · `ApiErrorResponse` · `ApiFunction` ·
`SqlParamType` · `SqlStateMapper` · `DatabaseFunctionGateway` · `RestApi` ·
`ApiWebConfig` · `BearerTokens`

Of these, only three carry behaviour the AI relies on:

| Class | What the AI relies on |
|---|---|
| `ApiFunction` | the enum of the approved functions. `GET_MY_SKILLS`, `LIST_MY_REQUESTS`, `LIST_MY_SESSIONS` and `GET_MY_WALLET` are the only four the AI calls |
| `DatabaseFunctionGateway` | `callOne` / `callMany` — the only door to the data |
| `BearerTokens` | `require(authorization)` — the only place a header is read |

## 3. The frontend — the dependency direction

```
  store/ai.js ──► services/aiApi.js ──► services/httpClient.js   (the only HTTP door)
                       │                    └──► ApiError, the one error shape
                       ├──► services/authSession.js  (readAccessToken, clearAccessToken)
                       └──► services/demoMode.js      (the demo gate)

  store/ai.js ──► services/aiFallback.js (the ONE scripted matcher)
  the surfaces ──► store/ai.js  (useAiStore) and services/aiApi.js (aiApi.ask)
```

| Module | Who owns it | Can Alaa change it? |
|---|---|---|
| `services/httpClient.js` | the project | **no** — vendored verbatim |
| `services/authSession.js` | the project | **no** — vendored verbatim |
| `services/demoMode.js` | the project | **no** — vendored verbatim |
| `services/apiConfig.js` | the project | **no** — vendored verbatim |
| `services/aiApi.js` | **the AI feature** | yes — it is yours |
| `services/aiFallback.js` | **the AI feature** | yes — it is yours |
| `store/ai.js` | **the AI feature** | yes — it is yours |

**The browser reaches exactly three routes** and nothing else:
`/api/ai/messages`, `/api/ai/status`, `/api/ai/topics`. There is **no provider call in
the browser, ever** — the key is never in the frontend.

## 4. The external dependencies

### The backend — nothing new

| Dependency | Where it comes from | Why it is safe |
|---|---|---|
| Spring Boot 4.1.2 | the parent pom | the project's own version |
| `spring-boot-starter-web` | already there | it brings Spring MVC, Tomcat, Jackson 3 **and `RestClient`** — the HTTP client of the provider adapter |
| `spring-boot-starter-jdbc` | already there | only because the vendored `DatabaseFunctionGateway` imports `JdbcTemplate`. The sandbox has **no** DataSource |
| `spring-boot-starter-validation` | already there | the bean-validation annotations of the request bodies |
| `tools.jackson.databind` | Jackson 3, via the web starter | the JSON reader and writer |

**No PostgreSQL driver. No Flyway. No new HTTP library.** The real `pom.xml` needs **no
change** — except `java.version` going back to 21.

### The frontend — nothing new

| Dependency | Why it is safe |
|---|---|
| `zustand` | the pattern the project's store already uses |
| `vite` + `@vitejs/plugin-react` | the harness only; the product's own build is untouched |
| `node --test` | the runner of the frontend suite; the project already uses it |

## 5. The assumptions — the ones that are **not** proven here

| # | Assumption | If it is false |
|---|---|---|
| 1 | The real `sb_get_my_skills` / `sb_list_my_requests` / `sb_list_my_sessions` / `sb_get_my_wallet` return **the same field names** as the sandbox's double | the projection drops a field that exists, or keeps one that does not → **check 1 of the acceptance criteria** |
| 2 | The real database raises `SB062` for a suspended account and the token states for an unusable token | the AI layer would answer `AI007` instead of `AI003`/`AI002` → the translation is in `AiService.translate`, one place |
| 3 | The real deployment's origins are known | the browser refuses the call with a CORS error → one configuration value |
| 4 | The provider the owner picks speaks the OpenAI-compatible shape | `OpenAiCompatibleAiProvider` is replaced by **one new class** → nothing else changes |
| 5 | The product's session code can hand a refresh function to `createAiApi` | there is no renewal and no retry, and a 401 is simply reported (honest, but not a renewed session) |
| 6 | The catalogue can be read through `SkillCatalogReader.catalog()` | the `AiTopicSource` implementation is written against the real reader |

Every one of them has a named place to fail, and none of them needs a change to the
contracts.
