# The vendored modules

This folder holds four files that were **copied verbatim** out of the
production project. They are the contract surface of the AI feature: the new
modules import them, and they import nothing.

| File | What it is | Who owns it |
|---|---|---|
| `httpClient.js` | the one door to the HTTP API — the base URL, the JSON, the timeout, the error shape, and the ONE renewal + ONE retry | the CORE owner's |
| `apiConfig.js` | where the base URL of the API comes from (`VITE_API_URL`, and `/api` when nothing is set) | the CORE owner's |
| `authSession.js` | where the access token lives — `sessionStorage`, key `skillbridge-access-token` | the CORE owner's |
| `demoMode.js` | the answer to "is this build the demo?" — `VITE_DEMO_MODE === "true"` **and** `MODE === "demo"` | the CORE owner's |

## The rules

1. **Do not edit them.** They are copies of files that are already in the
   production project. A change here is a change to the production project
   that is not visible in the production project — the worst kind of change.
   If one of them has to change, it changes THERE, and the copy is refreshed.

2. **Do not copy them into the production project again.** They are already
   there. `src/services/httpClient.js`, `src/services/apiConfig.js`,
   `src/services/authSession.js` and `src/services/demoMode.js` are the
   production files; the copies in this sandbox are only the sandbox's view
   of them.

3. **Do not reformat them.** They were copied byte for byte, and a
   reformat would make a diff against the production file meaningless.

## The imports

Because the copies live in the same folder as the modules that use them,
the import paths are **identical** to the production ones:

```js
// src/services/aiApi.js
import { ApiError, createHttpClient } from "./httpClient.js";
import { apiBaseUrl } from "./apiConfig.js";
import { clearAccessToken, readAccessToken } from "./authSession.js";
import { demoMode } from "./demoMode.js";
```

So `aiApi.js` and `aiFallback.js` can be copied into `src/services/` of the
production project unchanged, and `store/ai.js` into `src/store/` unchanged.
Nothing has to be rewritten on the way in, and nothing in these three files
may import anything else from the project — not the catalogue, not the mock
data, not the auth store, not the old `api.js`.

## What the three new modules may depend on

| Module | May import |
|---|---|
| `src/services/aiFallback.js` | nothing at all — it is pure |
| `src/services/aiApi.js` | the four files above, and `aiFallback.js` |
| `src/store/ai.js` | `zustand`, `../services/aiApi.js`, `../services/aiFallback.js` |

No provider key, no provider base URL and no provider name is written in any
of them, and none may ever be: the browser only ever calls `/api/ai/messages`,
`/api/ai/status` and `/api/ai/topics`.
