# The vendored files of the sandbox

Ten files under `src/main/java/com/skillbridge/backend/api/` are **verbatim
copies** of the classes of the production backend. They are the contract
surface of this sandbox: the AI package is written against them, and the
sandbox compiles because they compile.

| File | What it is |
| --- | --- |
| `ApiException.java` | the refusal the HTTP layer raises itself |
| `ApiExceptionHandler.java` | the one place where a failure becomes an HTTP response |
| `ApiErrorResponse.java` | the shape of the one error envelope |
| `ApiFunction.java` | the allowlist of the database functions |
| `SqlParamType.java` | the parameter types of those functions |
| `SqlStateMapper.java` | the translation table from a SQLSTATE to an HTTP status |
| `DatabaseFunctionGateway.java` | the one door to the business logic |
| `RestApi.java` | the annotation that puts a controller under the `/api` prefix |
| `ApiWebConfig.java` | the prefix and the CORS origins |
| `auth/BearerTokens.java` | the one place where an `Authorization` header is read |

## The rules

1. **Do not edit them.** They are copies of the production classes. A change
   here is a change that is not in the production project, and the sandbox
   would then test something that does not exist.
2. **Do not copy them into the production project again.** They are already
   there — the ten files above are the same ten classes that live in
   `backend/src/main/java/com/skillbridge/backend/api/`. The integration step
   copies the **AI package** (`com.skillbridge.backend.api.ai`) and the
   sandbox wiring, and nothing else.
3. **Do not add the AI codes to `SqlStateMapper`.** AI001 to AI007 are
   application codes, not SQLSTATEs. They travel through `ApiException` into
   the shared handler, and `SqlStateMapper` stays exactly as it is.

## What the sandbox adds next to them

- `com.skillbridge.backend.api.ai.**` — the deliverable: the assistant.
- `com.skillbridge.backend.sandbox.**` — the wiring of the sandbox: the
  application, the data double and the topic source. None of this is copied
  into the production project.
