# The package manifest — exactly what you received

**The package root** is the `sandbox-ai/` folder this file lives in. Everything below is
inside it. Nothing else was handed over, and nothing else is needed.

**The classification is machine-readable and verified**: `manifest-rules.csv` holds one
rule per path group (class + reason), `verify-manifest.ps1` applies it to every file of
the package and fails when a file is unclassified or when anything unsafe is in the
delivered set, and `delivered-files.txt` is the exact list it produced.

```powershell
pwsh .\handoff\verify-manifest.ps1
```

Last run: **100 files delivered · 107 excluded · 0 unclassified · all safety checks
green** (no `.env`, no key-shaped value, no credential file, no connection string, no
build output, no installed dependency, invented e-mail addresses only).

---

## 1. What you receive

### The deliverable — the code that goes into SkillBridge

| Folder | What | Count |
|---|---|---|
| `backend-impl/src/main/java/com/skillbridge/backend/api/ai/` | **the AI backend** — 21 classes, of which **20 are copied** and one (`MockAiProvider`) is a sandbox tool that stays behind | 21 |
| `frontend-impl/src/services/aiFallback.js` | the scripted matcher (the ONE matcher) | 1 |
| `frontend-impl/src/services/aiApi.js` | the HTTP client of the assistant | 1 |
| `frontend-impl/src/store/ai.js` | the conversation store | 1 |

### The reference — the truth you code against

| Folder | What |
|---|---|
| `contracts/` | 5 contracts: the messages route, the error codes, the status route, the topics route, the provider-adapter seam |
| `scenarios/` | `scenarios.json` (T‑1…T‑34, the single source of truth) and `matrix.md` (the readable view) |
| `fixtures/` | synthetic members and a synthetic catalogue — **invented values only** |
| `CONTRACT-MAPPING.md` | every file, its source path, its destination, its transfer status |
| `README.md`, `HANDOFF.md`, `OWNER-DECISIONS.md` | the package's own entry points |

### The tests — the proof

| Suite | Where | Count |
|---|---|---|
| backend | `backend-impl/src/test/` | 59 tests in 16 classes (JUnit 5 + AssertJ + MockMvc) |
| frontend | `frontend-impl/scripts/tests/` | 30 tests in 3 files (`node --test`) |
| browser | `frontend-impl/scripts/qa/check-ai.mjs` | 11 assertions in one headless-Chrome run |

### The harness and the tooling

| Path | What |
|---|---|
| `frontend-impl/harness/` | a **disposable** page: one button per state. Not part of the product. |
| `frontend-impl/scripts/qa/check-ai.mjs` | the browser check (T‑21…T‑23) |
| `backend-impl/run-mock.ps1` · `run-real.ps1` · `run-real.sh` | the launchers (mock provider / real provider) |
| `backend-impl/pom.xml` | the dependency set — **no PostgreSQL driver, no Flyway** |
| `frontend-impl/package.json` · `package-lock.json` · `vite.config.js` · `index.html` | the frontend build |

### The landing instructions

| Path | What |
|---|---|
| `integration/INTEGRATION-CHECKLIST.md` | the order of the landing, step by step |
| `integration/ai-surfaces.excerpt.md` | the AI-relevant regions of the two existing surface files |
| `handoff/` | this folder — the map |

### The compile set — verbatim copies of the project's shared classes

These are **byte-for-byte identical** to the real project's files (SHA‑256 verified,
14 of 14). They are here so that "it compiles in the sandbox" means "it compiles in
production".

| Kind | Files | Rule |
|---|---|---|
| Java (10) | `api/ApiException` · `ApiExceptionHandler` · `ApiErrorResponse` · `ApiFunction` · `SqlParamType` · `SqlStateMapper` · `DatabaseFunctionGateway` · `RestApi` · `ApiWebConfig` · `auth/BearerTokens` | **never edit them** — they are the project's own classes |
| JavaScript (4) | `src/services/httpClient.js` · `apiConfig.js` · `authSession.js` · `demoMode.js` | **never edit them** — they are the project's own modules |

They are already in the real project: **do not copy them again**, just import them.

---

## 2. What you do **NOT** receive — and why

| Not included | Why it is not needed |
|---|---|
| **The SkillBridge repository** | Every contract you depend on is in `contracts/` and in the verbatim copies. The rest is CORE business logic your feature must not touch. |
| **The protected database, its configuration, its migrations** | The sandbox has **no** database: the PostgreSQL driver is not even on the classpath. `DatabaseFunctionGateway` is answered by a data double with the same shapes and the same SQLSTATEs. |
| **`.env.local`, the OIDC secrets, the session secrets, any credential** | They belong to the real deployment. `.env.example` is the **template**: every value in it is empty or a placeholder. |
| **The admin, dispute and moderation code** | The AI inherits no administrative capability. Those functions are simulated as **hard failures**, so a violation is a failing test. |
| **Real member data** | Invented fixtures only (`example.invalid` addresses, invented ids). |
| **The two existing surface files** (`AiChatPage.jsx`, `FloatingAiAssistant.jsx`) | You develop against them and `integration/ai-surfaces.excerpt.md` gives you their AI-relevant regions. The wiring itself is applied when the work lands. |
| **The real scripted-answer text** | It is the product's copy and it changes when a model becomes reachable. You get a **placeholder corpus** with the same behaviour and the same interface. |
| **The build output** (`backend-impl/target/`, `frontend-impl/dist/`) and `node_modules/` | Produced by the build, never handed over. `npm install` and `mvn test` recreate them. |

---

## 3. What you receive that is **not** to be copied into the project

| Path | Why it stays behind |
|---|---|
| `api/ai/MockAiProvider.java` | the deterministic local double of a provider. It is a **sandbox and test tool**: it is registered only when `SKILLBRIDGE_AI_PROVIDER=mock`, and the guard refuses that outside a sandbox, a test or a demo. It never answers in production. |
| `backend/…/sandbox/**` (4 classes) | the sandbox application, the data double, the fixtures holder and the sandbox topic source. In production the real gateway and the real catalogue answer. |
| `backend-impl/src/main/resources/application.yml` · `application-sandbox.yml` | the sandbox's ports, CORS and fixtures path. Only the `skillbridge.ai.*` block is adapted into the real configuration. |
| `frontend-impl/harness/**` | the disposable harness. The product's own surfaces replace it. |
| `fixtures/**` | the sandbox's stand-in for the database. |

`CONTRACT-MAPPING.md` says this **file by file**, and `INTEGRATION-DESTINATIONS.md` is
the condensed version of it.

---

## 4. The rules of the pack

1. **`.env` is gitignored, never committed, never shared.** Copy `.env.example` to `.env`
   only when you need the real provider.
2. **The key is yours, on your machine.** It is read by the server from the environment
   and by nothing else — never in a source file, never in the browser, never in a log.
3. **No Java-21-only language feature is used**, so the module compiles unchanged on the
   production baseline. The baseline in `pom.xml` is 17 — **set it back to 21** when the
   package is integrated (the module was built and tested on 21.0.5 as well).
4. **The vendored files are never edited.** If a change seems to need one, that is a
   signal to stop and ask the owner.
5. **The tests are the truth.** A test may be strengthened; a test may never be weakened
   or deleted to make something pass.
